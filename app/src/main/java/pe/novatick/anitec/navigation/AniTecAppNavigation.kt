package pe.novatick.anitec.navigation

import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.*
import pe.novatick.anitec.BuildConfig
import pe.novatick.anitec.R
import pe.novatick.anitec.features.auth.domain.AuthProblem
import pe.novatick.anitec.features.auth.domain.Role
import pe.novatick.anitec.features.auth.presentation.*
import pe.novatick.anitec.features.linking.domain.LinkingRepository
import pe.novatick.anitec.features.linking.presentation.VeterinaryLinkingShell
import pe.novatick.anitec.features.livestock.domain.LivestockRepository
import pe.novatick.anitec.features.livestock.presentation.RancherMainContainer
import pe.novatick.anitec.ui.components.GreenStatusBarBackground
import pe.novatick.anitec.ui.theme.NeutralDark
import pe.novatick.anitec.ui.theme.PrimaryGreenAccent

@Composable
fun AniTecAppNavigation(vm: AuthViewModel,registration: RegistrationViewModel?=null,livestock: LivestockRepository?=null,linking: LinkingRepository?=null) {
    val profile by vm.profile.collectAsState()
    val state by vm.uiState.collectAsState()
    var firstPublicEntry by rememberSaveable { mutableStateOf(true) }
    SideEffect {
        if (profile != null || state.problem == AuthProblem.RELOGIN)
            firstPublicEntry = false
    }
    LaunchedEffect(profile?.id) { if(profile!=null) registration?.abandon() }
    val onLogout: () -> Unit = {
        // Restored identities may never have visited the public splash in this process.
        // Select login before clearing identity, so the newly composed public graph is correct.
        firstPublicEntry = false
        vm.logout()
    }
    // Separate composition and back stack for authenticated identities. Logout disposes all private routes.
    key(profile?.id,profile?.role) {
        if(profile != null) {
            Box(Modifier.fillMaxSize()) {
                val lab = BuildConfig.API_ENVIRONMENT == "LAB"
                Column(if (lab) Modifier.fillMaxSize().statusBarsPadding() else Modifier.fillMaxSize()) {
                    if (lab) Text(stringResource(R.string.alpha_lab),
                        modifier = Modifier.fillMaxWidth().background(PrimaryGreenAccent)
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                            .padding(horizontal = 12.dp),
                        color = NeutralDark)
                    Box(Modifier.weight(1f)) {
                        when(profile!!.role) {
                            Role.GANADERO -> livestock?.let { RancherMainContainer(onNavigateToLogin=onLogout,livestock=it,profile=requireNotNull(profile),linking=linking) }
                            Role.VETERINARIO -> if(linking!=null) VeterinaryLinkingShell(linking,profile!!,onLogout)
                        }
                    }
                }
                GreenStatusBarBackground()
            }
        } else if(state.restoring) {
            Box(Modifier.fillMaxSize(),contentAlignment=androidx.compose.ui.Alignment.Center) { CircularProgressIndicator() }
        } else {
            val nav=rememberNavController()
            val regState=registration?.uiState?.collectAsState()?.value
            val language=if(androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language=="en") "en" else "es"
            val backEntry by nav.currentBackStackEntryAsState()
            if (backEntry?.destination?.route in listOf("login", "register", "verify_email")) ProtectCredentialWindow()
            LaunchedEffect(backEntry?.destination?.route) {
                val route=backEntry?.destination?.route
                if(route!=null && route!="login") vm.clearVerificationContext()
                if(route!=null && route !in listOf("register","verify_email") && regState?.step!=RegistrationStep.COMPLETE) registration?.abandon()
            }
            LaunchedEffect(regState?.step) {
                when(regState?.step) {
                    RegistrationStep.VERIFY -> if(nav.currentDestination?.route!="verify_email") nav.navigate("verify_email")
                    RegistrationStep.COMPLETE -> { registration?.abandon(); vm.notice(Notice.VERIFIED); nav.navigate("login") { popUpTo(nav.graph.id) { inclusive=false } } }
                    else -> Unit
                }
            }
            val publicStart=remember { if(firstPublicEntry && state.problem != AuthProblem.RELOGIN) "splash" else "login" }
            NavHost(navController=nav,startDestination=publicStart) {
                composable("splash") {
                    SplashScreen(onTimeout={ firstPublicEntry=false; nav.navigate("welcome") { popUpTo("splash") { inclusive=true } } })
                }
                composable("welcome") {
                    WelcomeScreen(onNavigateToLogin={ nav.navigate("login") },onNavigateToRegister={ nav.navigate("register") })
                }
                composable("login") {
                    LoginScreen(onNavigateToRegister={ nav.navigate("register") },onForgotPasswordClick={ vm.notice(Notice.RECOVERY) },
                        onContinueVerification={ vm.continueVerification { email,password -> registration?.continueVerification(email,password) } },unverified=state.unverified,
                        onLogin=vm::login,busy=state.busy,problem=state.problem,notice=state.notice,onRetryRestore=vm::restore,onRetryLogout=vm::logout,logoutBlocked=state.logoutBlocked,retryLogout=state.retryLogout)
                }
                // Public registration never creates an authenticated identity.
                composable("register") {
                    if(registration!=null && regState!=null) {
                        androidx.activity.compose.BackHandler { registration.abandon(); if(!nav.popBackStack()) nav.navigate("login") { popUpTo(nav.graph.id) { inclusive=false } } }
                        RegisterScreen(onSubmit={ registration.register(it,language) },state=regState,
                            onNavigateToLogin={ registration.abandon(); nav.navigate("login") { popUpTo(nav.graph.id) { inclusive=false } } })
                    }
                }
                composable("verify_email") {
                    if(registration!=null && regState!=null && regState.step==RegistrationStep.VERIFY) {
                        androidx.activity.compose.BackHandler { registration.abandon(); nav.navigate("login") { popUpTo(nav.graph.id) { inclusive=false } } }
                        VerifyEmailScreen(state=regState,onVerify=registration::verify,
                            onResend={ registration.resend(it,language) },
                            passwordDraft=registration::passwordDraftForEntry,onPasswordChange=registration::updatePasswordDraft,
                            onDismissPassword=registration::dismissPasswordPrompt,
                            onChangeEmailClick={ registration.abandon(true); nav.navigate("register") { popUpTo(nav.graph.id) { inclusive=false } } },
                            onLogin={ registration.abandon(); nav.navigate("login") { popUpTo(nav.graph.id) { inclusive=false } } })
                    }
                }
            }
        }
    }
}

@Composable
private fun ProtectCredentialWindow() {
    val window = LocalActivity.current?.window
    DisposableEffect(window) {
        val flag = WindowManager.LayoutParams.FLAG_SECURE
        val original = window?.attributes?.flags?.and(flag) == flag
        window?.addFlags(flag)
        onDispose { if (!original) window?.clearFlags(flag) }
    }
}
