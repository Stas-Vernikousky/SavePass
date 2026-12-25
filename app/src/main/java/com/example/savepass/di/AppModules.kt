package com.example.savepass.di

import android.content.Context
import com.example.savepass.data.drive.DriveBackupDataSource
import com.example.savepass.data.drive.DriveBackupDataSourceImpl
import com.example.savepass.data.local.EntryDao
import com.example.savepass.data.local.VaultDatabase
import com.example.savepass.data.repository.VaultRepositoryImpl
import com.example.savepass.data.settings.DataStoreSettingsRepository
import com.example.savepass.data.settings.SettingsRepository
import com.example.savepass.data.work.WorkManagerSyncScheduler
import com.example.savepass.data.icon.IconFetcher
import com.example.savepass.data.icon.IconSource
import com.example.savepass.data.update.GithubUpdateRepository
import com.example.savepass.domain.repository.AppUpdateRepository
import com.example.savepass.core.crypto.FieldCodec
import com.example.savepass.core.crypto.VaultCrypto
import com.example.savepass.core.sync.SyncScheduler
import com.example.savepass.domain.repository.VaultRepository
import androidx.room.Room
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

@Module
@InstallIn(SingletonComponent::class)
abstract class BindingModule {

    @Binds
    @Singleton
    abstract fun bindSettingsRepository(impl: DataStoreSettingsRepository): SettingsRepository

    @Binds
    @Singleton
    abstract fun bindVaultRepository(impl: VaultRepositoryImpl): VaultRepository

    @Binds
    @Singleton
    abstract fun bindDriveBackupDataSource(impl: DriveBackupDataSourceImpl): DriveBackupDataSource

    @Binds
    @Singleton
    abstract fun bindSyncScheduler(impl: WorkManagerSyncScheduler): SyncScheduler

    /** The live crypto session doubles as the production FieldCodec. */
    @Binds
    @Singleton
    abstract fun bindFieldCodec(impl: VaultCrypto): FieldCodec

    @Binds
    @Singleton
    abstract fun bindAppUpdateRepository(impl: GithubUpdateRepository): AppUpdateRepository

    @Binds
    @Singleton
    abstract fun bindIconSource(impl: IconFetcher): IconSource
}

@Module
@InstallIn(SingletonComponent::class)
object DataModule {

    @Provides
    @Singleton
    fun provideGson(): Gson = GsonBuilder().disableHtmlEscaping().create()

    @Provides
    @Singleton
    fun provideVaultDatabase(@ApplicationContext context: Context): VaultDatabase =
        Room.databaseBuilder(context, VaultDatabase::class.java, VaultDatabase.NAME)
            .addMigrations(VaultDatabase.MIGRATION_1_2)
            .build()

    @Provides
    fun provideEntryDao(database: VaultDatabase): EntryDao = database.entryDao()

    /** Application-wide scope for fire-and-forget work (e.g. crypto init). */
    @Provides
    @Singleton
    fun provideApplicationScope(): CoroutineScope =
        CoroutineScope(SupervisorJob() + Dispatchers.Default)
}
