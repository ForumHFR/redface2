package fr.forumhfr.redface2.core.database.di

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import fr.forumhfr.redface2.core.database.RedfaceDatabase
import fr.forumhfr.redface2.core.database.dao.EditorDraftDao
import fr.forumhfr.redface2.core.database.dao.FlagDao
import fr.forumhfr.redface2.core.database.dao.MpReadPositionDao
import fr.forumhfr.redface2.core.database.dao.MpStorageLocationDao
import fr.forumhfr.redface2.core.database.dao.PrivateMessageContentDao
import fr.forumhfr.redface2.core.database.dao.TopicDao
import fr.forumhfr.redface2.core.database.dao.UploadedImageDao
import fr.forumhfr.redface2.core.database.migrations.MIGRATION_10_11
import fr.forumhfr.redface2.core.database.migrations.MIGRATION_11_12
import fr.forumhfr.redface2.core.database.migrations.MIGRATION_12_13
import fr.forumhfr.redface2.core.database.migrations.MIGRATION_13_14
import fr.forumhfr.redface2.core.database.migrations.MIGRATION_14_15
import fr.forumhfr.redface2.core.database.migrations.MIGRATION_15_16
import fr.forumhfr.redface2.core.database.migrations.MIGRATION_16_17
import fr.forumhfr.redface2.core.database.migrations.MIGRATION_17_18
import fr.forumhfr.redface2.core.database.migrations.MIGRATION_18_19
import fr.forumhfr.redface2.core.database.migrations.MIGRATION_19_20
import fr.forumhfr.redface2.core.database.migrations.MIGRATION_1_2
import fr.forumhfr.redface2.core.database.migrations.MIGRATION_20_21
import fr.forumhfr.redface2.core.database.migrations.MIGRATION_21_22
import fr.forumhfr.redface2.core.database.migrations.MIGRATION_22_23
import fr.forumhfr.redface2.core.database.migrations.MIGRATION_23_24
import fr.forumhfr.redface2.core.database.migrations.MIGRATION_2_3
import fr.forumhfr.redface2.core.database.migrations.MIGRATION_3_4
import fr.forumhfr.redface2.core.database.migrations.MIGRATION_4_5
import fr.forumhfr.redface2.core.database.migrations.MIGRATION_5_6
import fr.forumhfr.redface2.core.database.migrations.MIGRATION_6_7
import fr.forumhfr.redface2.core.database.migrations.MIGRATION_7_8
import fr.forumhfr.redface2.core.database.migrations.MIGRATION_8_9
import fr.forumhfr.redface2.core.database.migrations.MIGRATION_9_10
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideRedfaceDatabase(
        @ApplicationContext context: Context,
    ): RedfaceDatabase = Room.databaseBuilder(
        context,
        RedfaceDatabase::class.java,
        RedfaceDatabase.DATABASE_NAME,
    )
        .addMigrations(
            MIGRATION_1_2,
            MIGRATION_2_3,
            MIGRATION_3_4,
            MIGRATION_4_5,
            MIGRATION_5_6,
            MIGRATION_6_7,
            MIGRATION_7_8,
            MIGRATION_8_9,
            MIGRATION_9_10,
            MIGRATION_10_11,
            MIGRATION_11_12,
            MIGRATION_12_13,
            MIGRATION_13_14,
            MIGRATION_14_15,
            MIGRATION_15_16,
            MIGRATION_16_17,
            MIGRATION_17_18,
            MIGRATION_18_19,
            MIGRATION_19_20,
            MIGRATION_20_21,
            MIGRATION_21_22,
            MIGRATION_22_23,
            MIGRATION_23_24,
        )
        .build()

    @Provides
    fun provideTopicDao(database: RedfaceDatabase): TopicDao = database.topicDao()

    @Provides
    fun provideFlagDao(database: RedfaceDatabase): FlagDao = database.flagDao()

    @Provides
    fun provideMpReadPositionDao(database: RedfaceDatabase): MpReadPositionDao =
        database.mpReadPositionDao()

    @Provides
    fun provideEditorDraftDao(database: RedfaceDatabase): EditorDraftDao =
        database.editorDraftDao()

    @Provides
    fun provideUploadedImageDao(database: RedfaceDatabase): UploadedImageDao =
        database.uploadedImageDao()

    @Provides
    fun provideMpStorageLocationDao(database: RedfaceDatabase): MpStorageLocationDao =
        database.mpStorageLocationDao()

    @Provides
    fun providePrivateMessageContentDao(database: RedfaceDatabase): PrivateMessageContentDao =
        database.privateMessageContentDao()
}
