package io.github.simplelauncher.apps

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow

class FakeAppSource(val list: MutableList<AppInfo>) : AppSource {
    private val changeFlow = MutableSharedFlow<String?>()

    override fun loadApps(): List<AppInfo> = list.toList()
    override fun changes(): Flow<String?> = changeFlow

    suspend fun emitChange(pkg: String? = null) = changeFlow.emit(pkg)
}

fun app(label: String, pkg: String = label.lowercase(), cls: String = "$pkg.Main", user: Long = 0) =
    AppInfo(AppKey(pkg, cls, user), label)
