package io.github.simplelauncher.layout

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.layout.db.LauncherDatabase

fun inMemoryDb(): LauncherDatabase =
    Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), LauncherDatabase::class.java)
        .allowMainThreadQueries()
        .build()

fun key(pkg: String, user: Long = 0) = AppKey(pkg, "$pkg.Main", user)
