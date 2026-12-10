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

class TurnTransportsRecord : Record {
    @Field
    val udp: Boolean? = null

    @Field
    val tcp: Boolean? = null

    @Field
    val tls: Boolean? = null
}

class NatPolicyOptionsRecord : Record {
    @Field
    val iceEnabled: Boolean? = null

    @Field
    val stunEnabled: Boolean? = null

    @Field
    val stunServer: String? = null

    @Field
    val stunServerUsername: String? = null

    @Field
    val turnPassword: String? = null

    @Field
    val turnEnabled: Boolean? = null

    @Field
    val turnTransports: TurnTransportsRecord? = null

    @Field
    val turnConfigurationEndpoint: String? = null

    @Field
    val upnpEnabled: Boolean? = null

    @Field
    val natV4Address: String? = null

    @Field
    val natV6Address: String? = null

    @Field
    val forcedIceRelay: Boolean? = null
}

class CallOptionsRecord : Record {
    @Field
    val encryption: String? = null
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

    @Field
    val natPolicy: NatPolicyOptionsRecord? = null

    @Field
    val mediaEncryption: String? = null

    @Field
    val mediaEncryptionMandatory: Boolean? = null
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

    @Field
    val natPolicy: NatPolicyOptionsRecord? = null
}
