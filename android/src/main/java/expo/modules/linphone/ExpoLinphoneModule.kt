package expo.modules.linphone

import expo.modules.kotlin.modules.Module
import expo.modules.kotlin.modules.ModuleDefinition
import org.linphone.core.Factory

class ExpoLinphoneModule : Module() {
  override fun definition() = ModuleDefinition {
    Name("ExpoLinphone")

    Function("getCoreVersion") {
      val context = appContext.reactContext ?: throw Exception("React context is null")
      val core = Factory.instance().createCore(null, null, context)
      return@Function core.version
    }
  }
}