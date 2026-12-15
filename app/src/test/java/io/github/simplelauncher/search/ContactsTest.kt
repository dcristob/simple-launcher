package io.github.simplelauncher.search

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

class CountingProvider : ContentProvider() {
    override fun onCreate() = true
    override fun query(u: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?): Cursor? {
        calls++
        if (throwing) throw SecurityException("no")
        return null
    }
    override fun getType(u: Uri): String? = null
    override fun insert(u: Uri, v: ContentValues?): Uri? = null
    override fun delete(u: Uri, s: String?, a: Array<String>?) = 0
    override fun update(u: Uri, v: ContentValues?, s: String?, a: Array<String>?) = 0

    companion object {
        var calls = 0
        var throwing = false
    }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class ContactsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before fun setUp() {
        CountingProvider.calls = 0
        CountingProvider.throwing = false
        Robolectric.buildContentProvider(CountingProvider::class.java)
            .create(ProviderInfo().apply { authority = "com.android.contacts" })
    }

    @Test fun noPermissionNoQuery() = runBlocking {
        assertTrue(AndroidContacts(context).search("an").isEmpty())
        assertEquals(0, CountingProvider.calls)
    }

    @Test fun securityExceptionGivesEmpty() = runBlocking {
        shadowOf(context as android.app.Application).grantPermissions(android.Manifest.permission.READ_CONTACTS)
        CountingProvider.throwing = true
        assertTrue(AndroidContacts(context).search("an").isEmpty())
        assertEquals(1, CountingProvider.calls)
    }

    @Test fun blankQueryEmpty() = runBlocking {
        shadowOf(context as android.app.Application).grantPermissions(android.Manifest.permission.READ_CONTACTS)
        assertTrue(AndroidContacts(context).search("  ").isEmpty())
        assertEquals(0, CountingProvider.calls)
    }

    @Test fun dialIntentHasTelUri() {
        val i = dialIntent("+34 600")
        assertEquals(Intent.ACTION_DIAL, i.action)
        assertEquals("tel", i.data!!.scheme)
        assertEquals("+34 600", i.data!!.schemeSpecificPart)
    }
}
