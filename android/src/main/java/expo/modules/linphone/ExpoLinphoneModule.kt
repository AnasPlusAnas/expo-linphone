package expo.modules.linphone

import expo.modules.kotlin.exception.CodedException
import expo.modules.kotlin.modules.Module
import expo.modules.kotlin.modules.ModuleDefinition
import expo.modules.kotlin.records.Field
import expo.modules.kotlin.records.Record
import org.linphone.core.Core
import org.linphone.core.Factory

// 1. Strongly-typed Kotlin representation of the JS `InitializeOptions` object
class InitializeOptionsRecord : Record {
  @Field
  val debug: Boolean = false
}

class ExpoLinphoneModule : Module() {
  // 2. Single engine instance for the entire module + lock object to prevent race conditions
  @Volatile
  private var core: Core? = null
  private val coreLock = Any()

  override fun definition() = ModuleDefinition {
    Name("ExpoLinphone")

    // 3. Async function runs on a background thread, returns a promise to JS
    AsyncFunction("initialize") { options: InitializeOptionsRecord ->
      synchronized(coreLock) {
        // check if already initialized
        core?.let { existingCore ->
          return@AsyncFunction mapOf(
            "version" to existingCore.version,
            "alreadyInitialized" to true
          )
        }

        val context = appContext.reactContext
          ?: throw CodedException("ERR_NO_CONTEXT", "Android React context is unavailable.", null)

        val enableDebug = options?.debug ?: false
        val factory = Factory.instance()
        factory.setDebugMode(enableDebug, "ExpoLinphone")

        val newCore = factory.createCore(null, null, context)
        // Automatically iterates Linphone's internal timers on Android's main looper
        newCore.isAutoIterateEnabled = true
        newCore.start()

        core = newCore
        return@AsyncFunction mapOf(
          "version" to newCore.version,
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

    // 4. Safety net: clean up native memory if the React Native host reloads or exits
    OnDestroy {
      synchronized(coreLock) {
        core?.stop()
        core = null
      }
    }

  }
}
