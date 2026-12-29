package com.pocketpets.app.data.repo

import androidx.room.withTransaction
import com.pocketpets.app.data.db.AppDatabase
import com.pocketpets.app.data.db.CareEventEntity
import com.pocketpets.app.data.db.PetCareUpdate
import com.pocketpets.app.data.db.PetEntity
import com.pocketpets.app.data.db.PetEnvironmentEntity
import com.pocketpets.app.data.db.SurpriseEntity
import com.pocketpets.app.domain.Coat
import com.pocketpets.app.domain.Pet
import com.pocketpets.app.domain.PetName
import com.pocketpets.app.domain.Species
import com.pocketpets.app.domain.StatAdjustments
import com.pocketpets.app.domain.StatDecay
import com.pocketpets.app.domain.behavior.CatState
import com.pocketpets.app.domain.behavior.PetEnvironment
import com.pocketpets.app.domain.behavior.Surprise
import com.pocketpets.app.domain.behavior.SurpriseRules
import com.pocketpets.app.domain.behavior.Waiting
import com.pocketpets.app.domain.park.Find
import com.pocketpets.app.domain.park.WalkResult
import com.pocketpets.app.util.RateLimiter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.TimeZone
import kotlin.random.Random
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

interface PetRepo {
    fun observeActive(): Flow<Pet?>

    fun observeAll(): Flow<List<Pet>>

    suspend fun getById(id: Long): Pet?

    suspend fun adopt(
        name: String,
        species: Species,
        coat: Coat,
    ): Long

    /** Changes only the name. A name that isn't [PetName.isValid] is ignored. */
    suspend fun rename(
        id: Long,
        name: String,
    )

    /**
     * The pet leaves for good, with everything that belongs to it. If it was the
     * current one, the first of those that are left comes next.
     */
    suspend fun release(id: Long)

    /** Returns false, and leaves the current pet alone, if there is no such pet. */
    suspend fun setActive(id: Long): Boolean

    suspend fun feed(id: Long)

    suspend fun clean(id: Long)

    suspend fun pet(id: Long)

    suspend fun talk(id: Long)

    suspend fun groom(id: Long)

    /** Records a round with the mouse on a string in which the cat pounced [leaps] times. */
    suspend fun play(
        id: Long,
        leaps: Int,
    )

    /** Records a game of hide and seek in which the cat came out [rounds] times. */
    suspend fun hideAndSeek(
        id: Long,
        rounds: Int,
    )

    /** Records a walk in the park and adds what the cat brought home to its treasures. */
    suspend fun walk(result: WalkResult)

    /**
     * The player is with this pet now. Returns the surprise that waits for them,
     * maybe a new one if they have been away for long enough. Call it when they
     * come back and every minute they stay: that is how it knows how long they
     * were gone.
     */
    suspend fun comeBack(id: Long): Waiting?

    /** The player has sorted out the surprise: pays for it, and puts a gift on the shelf. Null if there was none any more. */
    suspend fun sortOut(id: Long): Waiting?

    /** The surprise is over without the player. */
    suspend fun dropSurprise(id: Long)

    suspend fun runDecayTick(id: Long)

    /** When the player last did something for this pet, or null if that was never or too long ago to know. */
    suspend fun lastCaredForAt(id: Long): Instant?

    /**
     * Latest persisted habitat snapshot for [id], or `null` if none has been
     * saved yet. Mirrors what [saveEnvironment] wrote, with transient
     * [CatState.momentary] states never appearing because the writer collapses
     * them to [CatState.Idle].
     */
    suspend fun getEnvironment(id: Long): PetEnvironment?

    /**
     * Upserts the per-pet habitat snapshot for [id]. [CatState.momentary]
     * states are duration-bounded by a `stateUntil` timer that isn't part of the
     * snapshot, so the writer collapses them to [CatState.Idle] before storage —
     * that's the only sanitisation; all other fields are stored as-is. Does
     * nothing for a pet that has been released.
     */
    suspend fun saveEnvironment(
        id: Long,
        env: PetEnvironment,
    )
}

class PetRepository(
    private val db: AppDatabase,
    private val clock: Clock,
    private val zone: TimeZone,
    private val rng: Random = Random.Default,
) : PetRepo {
    private val petDao = db.petDao()
    private val careDao = db.careEventDao()
    private val envDao = db.petEnvironmentDao()
    private val findDao = db.findDao()
    private val surpriseDao = db.surpriseDao()
    private val petLimiter = RateLimiter(maxInWindow = 5, window = 10.minutes, clock = clock)
    private val talkLimiter = RateLimiter(maxInWindow = 5, window = 10.minutes, clock = clock)
    private val groomLimiter = RateLimiter(maxInWindow = 3, window = 10.minutes, clock = clock)

    override fun observeAll(): Flow<List<Pet>> = petDao.observeAll().map { list -> list.map { it.toDomain() } }

    override fun observeActive(): Flow<Pet?> = petDao.observeActive().map { it?.toDomain() }

    override suspend fun getById(id: Long): Pet? = petDao.getById(id)?.toDomain()

    override suspend fun adopt(
        name: String,
        species: Species,
        coat: Coat,
    ): Long {
        val now = clock.now()
        val id =
            petDao.insert(
                PetEntity(
                    name = name.trim(),
                    species = species,
                    coat = coat,
                    bornAt = now,
                    hunger = 100f,
                    cleanliness = 100f,
                    happiness = 100f,
                    energy = 100f,
                    lastTickAt = now,
                    isActive = false,
                    poopCount = 0,
                    lastFedAt = null,
                ),
            )
        petDao.setActiveExclusive(id)
        return id
    }

    override suspend fun rename(
        id: Long,
        name: String,
    ) {
        if (PetName.isValid(name)) petDao.rename(id, name.trim())
    }

    override suspend fun release(id: Long) =
        db.withTransaction {
            val pet = petDao.getById(id) ?: return@withTransaction
            petDao.delete(id)
            careDao.deleteAll(id)
            if (pet.isActive) petDao.firstId()?.let { petDao.setActiveExclusive(it) }
        }

    override suspend fun setActive(id: Long): Boolean = petDao.setActiveExclusive(id)

    override suspend fun feed(id: Long) = mutate(id, "feed") { StatAdjustments.feed(it, clock.now()) }

    override suspend fun clean(id: Long) = mutate(id, "clean", StatAdjustments::clean)

    override suspend fun pet(id: Long) {
        if (petLimiter.tryAcquire(id)) mutate(id, "pet", StatAdjustments::pet)
    }

    override suspend fun talk(id: Long) {
        if (talkLimiter.tryAcquire(id)) mutate(id, "talk", StatAdjustments::talk)
    }

    override suspend fun groom(id: Long) {
        if (groomLimiter.tryAcquire(id)) mutate(id, "groom", StatAdjustments::groom)
    }

    override suspend fun play(
        id: Long,
        leaps: Int,
    ) = mutate(id, "play") { StatAdjustments.play(it, leaps) }

    override suspend fun hideAndSeek(
        id: Long,
        rounds: Int,
    ) = mutate(id, "hide") { StatAdjustments.hideAndSeek(it, rounds) }

    override suspend fun walk(result: WalkResult) =
        db.withTransaction {
            if (result.searches > 0) mutate(result.petId, "walk") { StatAdjustments.walk(it, result.searches, result.eaten) }
            result.find?.let { findDao.bringHome(result.petId, it.name, clock.now()) }
            surpriseDao.seen(result.petId, clock.now())
        }

    override suspend fun comeBack(id: Long): Waiting? =
        db.withTransaction {
            if (petDao.getById(id) == null) return@withTransaction null
            val now = clock.now()
            val before = surpriseDao.of(id) ?: SurpriseEntity(id, lastSeenAt = now)
            val waiting = if (before.waiting != null) waitingIn(before) else newSurprise(before, now)
            surpriseDao.save(
                if (before.waiting != null || waiting == null) {
                    before.copy(lastSeenAt = now)
                } else {
                    SurpriseEntity(id, now, waiting.kind.name, waiting.gift?.name, last = waiting.kind.name)
                },
            )
            waiting
        }

    private suspend fun newSurprise(
        before: SurpriseEntity,
        now: Instant,
    ): Waiting? =
        SurpriseRules.onReturn(
            away = now - before.lastSeenAt,
            last = surpriseNamed(before.last),
            bowlIsEmpty = envDao.getByPetId(before.petId)?.bowlFilled != true,
            owned = findDao.names(before.petId).let { names -> Find.entries.filter { it.name in names }.toSet() },
            rng = rng,
        )

    /** A gift that the cat has found somewhere else in the meantime is a sock now. */
    private suspend fun waitingIn(saved: SurpriseEntity): Waiting? {
        val kind = surpriseNamed(saved.waiting) ?: return null
        val gift = Find.entries.firstOrNull { it.name == saved.gift }
        return Waiting(kind, gift?.takeIf { it.name !in findDao.names(saved.petId) })
    }

    private fun surpriseNamed(name: String?): Surprise? = Surprise.entries.firstOrNull { it.name == name }

    override suspend fun sortOut(id: Long): Waiting? =
        db.withTransaction {
            val waiting = surpriseDao.of(id)?.let { waitingIn(it) } ?: return@withTransaction null
            surpriseDao.clear(id)
            waiting.gift?.let { findDao.add(id, it.name, clock.now()) }
            mutate(id, "surprise", StatAdjustments::sortOut)
            waiting
        }

    override suspend fun dropSurprise(id: Long) = surpriseDao.clear(id)

    override suspend fun runDecayTick(id: Long) {
        mutate(id, "auto_tick") { it }
    }

    override suspend fun lastCaredForAt(id: Long): Instant? = careDao.lastCareAt(id)

    override suspend fun getEnvironment(id: Long): PetEnvironment? = envDao.getByPetId(id)?.toDomain()

    override suspend fun saveEnvironment(
        id: Long,
        env: PetEnvironment,
    ) {
        val sanitised =
            if (env.catState.momentary) {
                env.copy(catState = CatState.Idle)
            } else {
                env
            }
        db.withTransaction {
            if (petDao.getById(id) != null) envDao.upsert(PetEnvironmentEntity.fromDomain(id, sanitised))
        }
    }

    /**
     * The only way to change a pet's stats. It reads, changes and writes in one
     * transaction, so the UI and the background worker can't overwrite each
     * other. The time is read inside it too: read earlier, it could be older
     * than the `lastTickAt` of a change that got in first.
     */
    private suspend fun mutate(
        id: Long,
        kind: String,
        transform: (Pet) -> Pet,
    ) {
        db.withTransaction {
            val raw = petDao.getById(id) ?: return@withTransaction
            val ticked = StatDecay.tick(raw.toDomain(), clock.now(), zone)
            val mutated = transform(ticked)
            petDao.updateCare(PetCareUpdate.fromDomain(mutated))
            careDao.insert(CareEventEntity(petId = id, kind = kind, at = clock.now()))
            careDao.pruneToLast100(id)
        }
    }
}
