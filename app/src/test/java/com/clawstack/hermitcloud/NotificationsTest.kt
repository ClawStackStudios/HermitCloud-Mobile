package com.clawstack.hermitcloud

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.clawstack.hermitcloud.crypto.ClawCrypto
import com.clawstack.hermitcloud.crypto.EncryptedDeviceVault
import com.clawstack.hermitcloud.data.local.HermitCloudDatabase
import com.clawstack.hermitcloud.data.local.entities.NotificationEntity
import com.clawstack.hermitcloud.data.remote.HermitCloudApiClient
import com.clawstack.hermitcloud.data.repository.NotificationRepository
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.net.InetSocketAddress

@RunWith(RobolectricTestRunner::class)
class NotificationsTest {

    private lateinit var context: Context
    private lateinit var db: HermitCloudDatabase
    private lateinit var server: HttpServer

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = HermitCloudDatabase.getInMemoryDatabase(context)
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.start()
    }

    @After
    fun tearDown() {
        db.close()
        server.stop(0)
    }

    @Test
    fun notificationDaoEnforcesStrictOwnerUuidIsolation() = runTest {
        val ownerA = ClawCrypto.generateUuid()
        val ownerB = ClawCrypto.generateUuid()

        db.notificationDao().upsertAll(
            listOf(
                NotificationEntity(
                    id = "n-a1",
                    ownerUuid = ownerA,
                    kind = "SHARE_VIEW_MILESTONE",
                    category = "share",
                    title = "Share reached 5 views",
                    message = "Your #fragment share was viewed 5 times.",
                    targetType = "share",
                    readAt = null,
                    createdAt = "2026-12-13T10:00:00Z"
                ),
                NotificationEntity(
                    id = "n-b1",
                    ownerUuid = ownerB,
                    kind = "NEW_SESSION_LOGIN",
                    category = "security",
                    title = "New sign-in",
                    message = "Another tenant signed in.",
                    targetType = "settings_security",
                    readAt = null,
                    createdAt = "2026-12-13T11:00:00Z"
                )
            )
        )

        val aItems = db.notificationDao().observeAll(ownerA).first()
        val bItems = db.notificationDao().observeAll(ownerB).first()
        assertEquals(listOf("n-a1"), aItems.map { it.id })
        assertEquals(listOf("n-b1"), bItems.map { it.id })
        assertEquals(1, db.notificationDao().observeUnreadCount(ownerA).first())

        // Cross-tenant markRead does not touch ownerB
        db.notificationDao().markRead(ownerA, "n-b1", "2026-12-13T12:00:00Z")
        assertEquals(1, db.notificationDao().observeUnreadCount(ownerB).first())
    }

    @Test
    fun notificationRepositoryGracefullyHandles404FromLegacyServer() = runTest {
        server.createContext("/api/notifications") { exchange ->
            val body = """{"success":false,"error":{"code":"ENDPOINT_NOT_FOUND","message":"Not found"}}""".toByteArray()
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(404, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }

        val vault = EncryptedDeviceVault(context)
        vault.panicWipeAll()
        val owner = ClawCrypto.generateUuid()
        vault.saveSession(
            token = "api-test-token",
            serverUrl = "http://127.0.0.1:${server.address.port}",
            ownerUuid = owner,
            username = "lucas",
            hashedKey = "hash",
            shellKey = ByteArray(32) { 1 },
            dedupKey = ByteArray(32) { 2 }
        )
        val apiClient = HermitCloudApiClient(
            deviceVault = vault,
            allowSelfSignedProvider = { true },
            onUnauthorized = {}
        )
        val repo = NotificationRepository(vault, db, apiClient)

        val result = repo.syncNotifications()
        assertTrue(result.isSuccess)
        assertTrue(result.getOrNull().orEmpty().isEmpty())
    }

    @Test
    fun migration3To4CreatesCachedNotificationsTable() {
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(object : SupportSQLiteOpenHelper.Callback(3) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS dummy (id TEXT PRIMARY KEY)")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                })
                .build()
        )
        val sqliteDb = helper.writableDatabase
        HermitCloudDatabase.MIGRATION_3_4.migrate(sqliteDb)
        sqliteDb.query("SELECT name FROM sqlite_master WHERE type='table' AND name='cached_notifications'").use { c ->
            assertTrue(c.moveToFirst())
        }
        sqliteDb.close()
    }
}
