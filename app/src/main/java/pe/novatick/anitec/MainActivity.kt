package pe.novatick.anitec

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import pe.novatick.anitec.core.di.AuthContainer
import pe.novatick.anitec.features.auth.presentation.*
import pe.novatick.anitec.navigation.AniTecAppNavigation
import pe.novatick.anitec.ui.components.WithGreenStatusBar
import pe.novatick.anitec.ui.theme.AniTecTheme

class MainActivity : ComponentActivity() {
    private lateinit var authModel: AuthViewModel
    override fun onStart() {
        super.onStart()
        if (::authModel.isInitialized) authModel.restore()
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container=AuthContainer(applicationContext)
        val provider=ViewModelProvider(this,object: ViewModelProvider.Factory {
            override fun <T: ViewModel> create(modelClass: Class<T>): T {
                return requireNotNull(modelClass.cast(if(modelClass==RegistrationViewModel::class.java) RegistrationViewModel(container.registration)
                    else AuthViewModel(container.repository)))
            }
        })
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.light(
            android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT))
        setContent { AniTecTheme {
            val vm=remember {provider[AuthViewModel::class.java]}
            val registration=remember {provider[RegistrationViewModel::class.java]}
            SideEffect {authModel=vm}
            WithGreenStatusBar {
                AniTecAppNavigation(vm,registration,container.livestock,container.linking)
            }
        } }
    }
}
