package expo.modules.linphone

import android.os.Handler
import android.os.Looper
import android.util.Log
import expo.modules.kotlin.exception.CodedException
import expo.modules.kotlin.modules.Module
import expo.modules.kotlin.modules.ModuleDefinition
import expo.modules.kotlin.records.Field
import expo.modules.kotlin.records.Record
import org.linphone.core.Account
import org.linphone.core.AccountListenerStub
import org.linphone.core.Core
import org.linphone.core.CoreListenerStub
import org.linphone.core.Factory
import org.linphone.core.RegistrationState
import org.linphone.core.TransportType

class InitializeOptionsRecord : Record {
  @Field
  val debug: Boolean = false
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

class ExpoLinphoneModule : Module() {
  // 2. Single engine instance for the entire module + lock object to prevent race conditions
  @Volatile
  private var core: Core? = null
  private val coreLock = Any()
  private val mainHandler = Handler(Looper.getMainLooper())

   private val accountListener = object : AccountListenerStub() {
    override fun onRegistrationStateChanged(
      account: Account,
      state: RegistrationState,
      message: String
    ) {
      val identity = account.params.identityAddress?.asStringUriOnly() ?: ""
      Log.d("ExpoLinphone", ">>> AccountListener fired: state=${state.name}, msg=$message, id=$identity")
      sendEvent(
        "onRegistrationStateChanged",
        mapOf(
          "state" to state.name,
          "message" to message,
          "identity" to identity
        )
      )
    }
  }

  private val coreListener = object : CoreListenerStub() {
    
  }

  private fun requireCore(): Core {
    return core ?: throw CodedException(
      "ERR_NOT_INITIALIZED",
      "Linphone Core is not initialized. Call initialize() first.",
      null
    )
  }


  override fun definition() = ModuleDefinition {
    Name("ExpoLinphone")

    // Declare event names that Kotlin is allowed to emit to JavaScript
    Events("onRegistrationStateChanged")

    // -------- Linphone core lifecycle methods --------
        AsyncFunction("initialize") { options: InitializeOptionsRecord? ->
      synchronized(coreLock) {
        core?.let { existingCore ->
          return@AsyncFunction mapOf(
            "version" to existingCore.version,
            "alreadyInitialized" to true
          )
        }

        val context = appContext.reactContext
          ?: throw CodedException("ERR_NO_CONTEXT", "Android React context is unavailable.", null)

        val enableDebug = options?.debug ?: false

            // Run createCore, addListener, AND start() together on the Main Looper thread
            val latch = java.util.concurrent.CountDownLatch(1)
            var createdVersion = ""
            mainHandler.post {
        val factory = Factory.instance()
        factory.setDebugMode(enableDebug, "ExpoLinphone")

        val newCore = factory.createCore(null, null, context)
              newCore.addListener(coreListener)
        newCore.isAutoIterateEnabled = true
        newCore.start()

        core = newCore
              createdVersion = newCore.version
              latch.countDown()
            }
            latch.await()

        return@AsyncFunction mapOf(
              "version" to createdVersion,
          "alreadyInitialized" to false
        )
      }
    }

    AsyncFunction("terminate") {
      synchronized(coreLock) {
        core?.let { existingCore ->
          existingCore.stop()
          core = null
        }
      }
    }

    Function("isInitialized") {
      return@Function core != null
    }

    // -------- Linphone registration methods --------
    AsyncFunction("register") { options: RegisterOptionsRecord ->
      synchronized(coreLock) {
        val activeCore = requireCore()

        if (options.username.isBlank() || options.domain.isBlank()) {
          throw CodedException("ERR_INVALID_ARGS", "username and domain are required.", null)
        }

        val factory = Factory.instance()

        val transportType = when (options.transport.uppercase()) {
          "TCP" -> TransportType.Tcp
          "TLS" -> TransportType.Tls
          "UDP" -> TransportType.Udp
          else -> throw CodedException(
            "ERR_INVALID_TRANSPORT",
            "Unsupported transport '${options.transport}'. Expected UDP, TCP, or TLS.",
            null
          )
        }

        val identityAddress = factory.createAddress("sip:${options.username}@${options.domain}")
          ?: throw CodedException("ERR_INVALID_URI", "Invalid SIP identity address.", null)

        options.displayName?.takeIf { it.isNotBlank() }?.let {
          identityAddress.displayName = it
        }

        val serverUri = if (options.port != null) {
          "sip:${options.domain}:${options.port}"
        } else {
          "sip:${options.domain}"
        }
        val serverAddress = factory.createAddress(serverUri)
          ?: throw CodedException("ERR_INVALID_URI", "Invalid SIP server address.", null)
        serverAddress.transport = transportType

        val effectiveAuthId = options.authId?.takeIf { it.isNotBlank() } ?: options.username
        val authInfo = factory.createAuthInfo(
          options.username,
          effectiveAuthId,
          options.password,
          null,
          null,
          options.domain,
          null
        )

        val accountParams = activeCore.createAccountParams()
        accountParams.identityAddress = identityAddress
        accountParams.serverAddress = serverAddress
        accountParams.isRegisterEnabled = true

        mainHandler.post {
          val account = activeCore.createAccount(accountParams)
          account.addListener(accountListener)
          activeCore.addAuthInfo(authInfo)
          activeCore.addAccount(account)
          activeCore.defaultAccount = account
        }
      }
    }

    AsyncFunction("unregister") {
      synchronized(coreLock) {
        val activeCore = requireCore()
        mainHandler.post {
          activeCore.defaultAccount?.let { account ->
            val clonedParams = account.params.clone()
            clonedParams.isRegisterEnabled = false
            account.params = clonedParams
          }
        }
      }
    }

    AsyncFunction("clearAccounts") {
      synchronized(coreLock) {
        val activeCore = requireCore()
        mainHandler.post {
          activeCore.accountList.forEach { it.removeListener(accountListener) }
          activeCore.clearAccounts()
          activeCore.clearAllAuthInfo()
        }
      }
    }

    Function("getRegistrationState") {
      val state = core?.defaultAccount?.state ?: RegistrationState.None
      return@Function state.name
    }

    OnDestroy {
      synchronized(coreLock) {
        core?.let { existingCore ->
          mainHandler.post {
            existingCore.accountList.forEach { it.removeListener(accountListener) }
            existingCore.removeListener(coreListener)
            existingCore.stop()
          }
        }
        core = null
      }
    }

  }
}
