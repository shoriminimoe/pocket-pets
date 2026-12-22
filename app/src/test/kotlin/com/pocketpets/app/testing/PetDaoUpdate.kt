package com.pocketpets.app.testing

import com.pocketpets.app.data.db.PetCareUpdate
import com.pocketpets.app.data.db.PetDao
import com.pocketpets.app.data.db.PetEntity

/** Saves the stats of [pet], for tests that set them up by copying a row. */
suspend fun PetDao.update(pet: PetEntity) = updateCare(PetCareUpdate.fromDomain(pet.toDomain()))
