package com.example

import android.content.Context
import com.example.data.local.AppDatabase
import com.example.data.local.CredentialsStore
import com.example.data.local.SettingsStore
import com.example.data.network.CdxApiClient
import com.example.data.network.LinkHarvesterClient
import com.example.data.network.Spn2ApiClient
import com.example.data.repository.ArchiveRepository
import com.example.worker.BatchWorkCoordinator

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: AppDatabase by lazy { AppDatabase.create(appContext) }
    val archiveRepository: ArchiveRepository by lazy { ArchiveRepository(database.archiveItemDao()) }
    val credentialsStore: CredentialsStore by lazy { CredentialsStore(appContext) }
    val settingsStore: SettingsStore by lazy { SettingsStore(appContext) }
    val spn2ApiClient: Spn2ApiClient by lazy { Spn2ApiClient() }
    val cdxApiClient: CdxApiClient by lazy { CdxApiClient() }
    val linkHarvesterClient: LinkHarvesterClient by lazy { LinkHarvesterClient() }
    val batchWorkCoordinator: BatchWorkCoordinator by lazy { BatchWorkCoordinator(appContext) }
}
