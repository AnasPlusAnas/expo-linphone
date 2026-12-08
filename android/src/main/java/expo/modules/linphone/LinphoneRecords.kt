package expo.modules.linphone

import expo.modules.kotlin.records.Field
import expo.modules.kotlin.records.Record

class NotificationOptionsRecord : Record {
    @Field
    val incomingTitle: String? = null

    @Field
    val ongoingTitle: String? = null

    @Field
    val answerButtonText: String? = null

    @Field
    val declineButtonText: String? = null

    @Field
    val hangupButtonText: String? = null

    @Field
    val incomingChannelName: String? = null

    @Field
    val ongoingChannelName: String? = null

    @Field
    val ringtoneEnabled: Boolean? = null

    @Field
    val smallIconName: String? = null
}

class InitializeOptionsRecord : Record {
    @Field
    val debug: Boolean = false

    @Field
    val notifications: NotificationOptionsRecord? = null

    @Field
    val verifyServerCertificates: Boolean = true

    @Field
    val verifyServerCN: Boolean = true
}

class RegisterOptionsRecord : Record {
    @Field
    val username: String = ""

    @Field
    val password: String = ""

    @Field
    val domain: String = ""

    @Field
    val transport: String = "UDP"

    @Field
    val port: Int? = null

    @Field
    val authId: String? = null

    @Field
    val displayName: String? = null
}
