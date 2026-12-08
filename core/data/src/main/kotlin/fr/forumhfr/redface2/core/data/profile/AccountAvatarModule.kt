package fr.forumhfr.redface2.core.data.profile

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import fr.forumhfr.redface2.core.domain.profile.AccountAvatarCache
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class AccountAvatarModule {
    @Binds
    @Singleton
    abstract fun bindAccountAvatarCache(impl: DataStoreAccountAvatarCache): AccountAvatarCache

    companion object {
        @Provides
        @Singleton
        @AccountAvatarDataStore
        fun provideAccountAvatarStore(@ApplicationContext context: Context): DataStore<Preferences> =
            PreferenceDataStoreFactory.create(
                corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
                produceFile = { context.preferencesDataStoreFile("account_avatars") },
            )
    }
}
