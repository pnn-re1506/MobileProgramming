package com.example.jetpacknavigatepeopleroomcrudmediastarter

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PersonDao {
    @Query("SELECT * FROM people ORDER BY id")
    fun getAll(): Flow<List<Person>>

    @Query("SELECT * FROM people WHERE id = :personId")
    suspend fun getById(personId: Int): Person?

    @Query("SELECT COUNT(*) FROM people")
    suspend fun count(): Int

    @Insert
    suspend fun insertAll(people: List<Person>)

    @Insert
    suspend fun insert(person: Person)

    @Update
    suspend fun update(person: Person)

    @Delete
    suspend fun delete(person: Person)

    // Test-only convenience: wipe the table so each instrumented test can
    // reseed from a known state. Nothing in the app's own UI ever calls
    // this — see the testing lecture for why it still belongs in the DAO
    // rather than in test code.
    @Query("DELETE FROM people")
    suspend fun deleteAll()
}
