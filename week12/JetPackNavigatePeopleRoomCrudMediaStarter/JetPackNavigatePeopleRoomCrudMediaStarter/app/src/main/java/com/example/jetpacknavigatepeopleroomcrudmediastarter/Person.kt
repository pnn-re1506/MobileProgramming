package com.example.jetpacknavigatepeopleroomcrudmediastarter

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "people")
data class Person(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val name: String,
    val age: Int,
    // Absolute path to a JPEG in this app's own private files directory
    // (see PhotoFiles.kt), or null if this person has no photo yet. Room
    // only ever stores this path, never the image bytes themselves — see
    // the instructor guide for why a file on disk, not a BLOB column, is
    // the right place for something this large.
    val photoPath: String? = null
)
