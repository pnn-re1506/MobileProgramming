package com.example.jetpacknavigatepeopleroomcrudmediastarter

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [Person::class], version = 1, exportSchema = false)
abstract class PeopleDatabase : RoomDatabase() {
    abstract fun personDao(): PersonDao

    companion object {
        @Volatile
        private var instance: PeopleDatabase? = null

        // Overridden by instrumented tests (see PeopleNavHostTest.kt) before
        // MainActivity is ever launched, so the real app and a real device's
        // own "people.db" are never touched by a test run. Production code
        // never sets this — it only ever reads the default.
        @Volatile
        var databaseName: String = "people.db"

        fun getInstance(context: Context): PeopleDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    PeopleDatabase::class.java,
                    databaseName
                ).build().also { instance = it }
            }
        }
    }
}
