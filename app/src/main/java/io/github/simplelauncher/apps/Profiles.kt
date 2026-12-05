package io.github.simplelauncher.apps

import android.content.ComponentName
import android.os.UserHandle
import android.os.UserManager

/** Resolves the persisted [AppKey.userSerial] back to a live [UserHandle]; null if the profile is gone. */
fun UserManager.userFor(key: AppKey): UserHandle? = getUserForSerialNumber(key.userSerial)

val AppKey.component: ComponentName get() = ComponentName(packageName, className)
