package pe.novatick.anitec.linking

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import pe.novatick.anitec.R
import pe.novatick.anitec.debug.DebugLinkingRepository
import pe.novatick.anitec.features.auth.domain.Role
import pe.novatick.anitec.features.linking.domain.*
import pe.novatick.anitec.features.linking.presentation.*
import pe.novatick.anitec.features.livestock.domain.CareSummary
import pe.novatick.anitec.ui.theme.AniTecTheme

class RecentCareResumeUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun foregroundReturnRefreshesCareAndRemovesCompletedVisitWithoutOpeningProfile() {
        val owner = object : LifecycleOwner {
            val registry = LifecycleRegistry(this)
            override val lifecycle: Lifecycle get() = registry
        }
        val visit = FarmerVisit(
            HomeVisit("visit", "Luna QA", "QA", System.currentTimeMillis()+180_000, "PROGRAMADA", "Control"),
            "QA-001", "QA Vet",
        )
        val care = RecentCare("animal", "Luna QA", CareSummary("attention", "Cuidados recientes QA", "QA Vet", "2026-11-30", "Observar"))
        var completed = false
        val repo = object : LinkingRepository by DebugLinkingRepository() {
            override val recentCareEnabled = true
            override suspend fun recentCare(page: Int, size: Int) =
                RecentCarePage(if (completed) listOf(care) else emptyList(), false)
            override suspend fun upcomingVisits() = if (completed) emptyList() else listOf(visit)
        }
        val recent = RecentCareViewModel(repo)
        val visits = FarmerVisitsViewModel(repo, Role.GANADERO)
        val resources = InstrumentationRegistry.getInstrumentation().targetContext.resources
        try {
            compose.runOnUiThread { owner.registry.currentState = Lifecycle.State.RESUMED }
            compose.setContent {
                CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                    AniTecTheme {
                        Column {
                            FarmerUpcomingHome(visits, {}, {})
                            RecentCareHome(recent, {}, {})
                        }
                    }
                }
            }
            compose.onNodeWithTag("farmer_visit_visit").assertExists()
            compose.onNodeWithText(resources.getString(R.string.clinical_recent_empty)).assertExists()
            compose.runOnIdle {
                owner.registry.currentState = Lifecycle.State.STARTED
                completed = true
                owner.registry.currentState = Lifecycle.State.RESUMED
            }
            compose.onNodeWithTag("farmer_visit_visit").assertDoesNotExist()
            compose.onNodeWithText("Cuidados recientes QA").assertExists()
        } finally {
            compose.runOnUiThread {
                owner.registry.currentState = Lifecycle.State.DESTROYED
                recent.close()
                visits.close()
            }
        }
    }
}
