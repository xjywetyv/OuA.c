package com.ouac.app

import android.app.Application
import com.ouac.app.agent.AgentEngine
import com.ouac.app.agent.automation.AutomationEngine
import com.ouac.app.agent.automation.AutomationStore
import com.ouac.app.agent.skill.SkillStore
import com.ouac.app.agent.skill.SkillsCatalog
import com.ouac.app.ai.ProviderManager
import com.ouac.app.device.DeviceController
import com.ouac.app.security.ApprovalManager
import com.ouac.app.util.SettingsStore

class OuAApplication : Application() {

    lateinit var store: SettingsStore
        private set
    lateinit var providerManager: ProviderManager
        private set
    lateinit var deviceController: DeviceController
        private set
    lateinit var approvalManager: ApprovalManager
        private set
    lateinit var agentEngine: AgentEngine
        private set
    lateinit var skillStore: SkillStore
        private set
    lateinit var automationStore: AutomationStore
        private set
    lateinit var automationEngine: AutomationEngine
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        store = SettingsStore.get(this)
        providerManager = ProviderManager(store).also { it.ensureDefaults() }
        skillStore = SkillStore.get(this)
        SkillsCatalog.reloadInstalled(skillStore)
        deviceController = DeviceController(this)
        approvalManager = ApprovalManager(store)
        automationStore = AutomationStore.get(this)
        automationEngine = AutomationEngine(deviceController, approvalManager, automationStore)
        agentEngine = AgentEngine(providerManager, deviceController, approvalManager, store,
            automationStore, automationEngine)
    }

    companion object {
        lateinit var instance: OuAApplication
            private set
    }

}
