package fr.forumhfr.redface2.core.domain.profile

import java.net.ProtocolException

/** The selected cookies no longer match the session that requested the profile. No GET was sent. */
class ProfileSessionChangedException : ProtocolException("HFR profile session changed before sending")
