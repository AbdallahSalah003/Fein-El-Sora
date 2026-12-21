package com.example.feinelsora.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [IndexedPhotoEntity::class], version = 1, exportSchema = false)
abstract class PhotoIndexDatabase : RoomDatabase() {
  abstract fun indexedPhotoDao(): IndexedPhotoDao

  companion object {
    private const val DATABASE_NAME = "photo_index.db"

    @Volatile private var instance: PhotoIndexDatabase? = null

    fun getInstance(context: Context): PhotoIndexDatabase =
      instance
        ?: synchronized(this) {
          instance
            ?: Room.databaseBuilder(
                context.applicationContext,
                PhotoIndexDatabase::class.java,
                DATABASE_NAME,
              )
              .fallbackToDestructiveMigration(dropAllTables = true)
              .build()
              .also { instance = it }
        }
  }
}
