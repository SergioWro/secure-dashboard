package com.thread.app

import android.app.Application
import android.content.Context
import com.thread.app.data.DatabaseKey
import com.thread.app.data.Settings
import com.thread.app.data.ThreadDatabase
import com.thread.app.data.ThreadRepository
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

class ThreadApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        TrashPurgeWorker.schedule(this)
    }
}

/** Manual dependency container; the app is small enough not to need a DI framework. */
class AppContainer(context: Context) {
    val settings = Settings(context)

    val database: ThreadDatabase by lazy {
        System.loadLibrary("sqlcipher")
        ThreadDatabase.build(context, SupportOpenHelperFactory(DatabaseKey(context).passphrase()))
    }

    val repository: ThreadRepository by lazy { ThreadRepository(database) }
}
