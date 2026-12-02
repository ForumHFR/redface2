package fr.forumhfr.redface2.core.data.profile

import javax.inject.Qualifier

/** Qualifies the Preferences DataStore dedicated to the current account's avatar. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class AccountAvatarDataStore
