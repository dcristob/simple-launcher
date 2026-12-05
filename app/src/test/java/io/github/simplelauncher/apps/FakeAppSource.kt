package io.github.simplelauncher.apps

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow

class FakeAppSource(val list: MutableList<AppInfo>) : AppSource {
    private val changeFlow = MutableSharedFlow<String?>()
    private val removalFlow = MutableSharedFlow<PackageRemoval>()

    var loadCount = 0
    override fun loadApps(): List<AppInfo> = list.toList().also { loadCount++ }
    override fun changes(): Flow<String?> = changeFlow
    override fun removals(): Flow<PackageRemoval> = removalFlow

    /** Presence per package name; unlisted packages are Present. */
    val presence = mutableMapOf<String, io.github.simplelauncher.layout.AppPresence>()
    override fun presence(key: AppKey) = presence[key.packageName] ?: io.github.simplelauncher.layout.AppPresence.Present

    suspend fun emitChange(pkg: String? = null) = changeFlow.emit(pkg)
    fun removalSubscribers() = removalFlow.subscriptionCount.value
    suspend fun emitRemoval(pkg: String, userSerial: Long) = removalFlow.emit(PackageRemoval(pkg, userSerial))
}

fun app(label: String, pkg: String = label.lowercase(), cls: String = "$pkg.Main", user: Long = 0) =
    AppInfo(AppKey(pkg, cls, user), label)
