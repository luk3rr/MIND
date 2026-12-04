/*
 * Filename: SettingsApi.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.contract.ConnectionResult
import com.luk3rr.mind.core.contract.CostInput
import com.luk3rr.mind.core.contract.CostOutput
import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.ModelsRefreshed
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.SetConsentInput
import com.luk3rr.mind.core.contract.SettingsSaveInput
import com.luk3rr.mind.core.contract.SettingsView
import com.luk3rr.mind.core.settings.SettingsService
import com.luk3rr.mind.core.workspaces.WorkspaceRegistry

/** The settings of the provider: get, save, clear the key, consent, costs, refresh the models, test the connection. */
interface SettingsApi {
    suspend fun get(): Result<SettingsView>

    suspend fun save(input: SettingsSaveInput): Result<EmptyOutput>

    suspend fun clearKey(): Result<EmptyOutput>

    suspend fun setConsent(input: SetConsentInput): Result<EmptyOutput>

    suspend fun getCost(input: CostInput): Result<CostOutput>

    suspend fun refreshModels(): Result<ModelsRefreshed>

    suspend fun testConnection(): Result<ConnectionResult>
}

internal class SettingsApiImpl(
    private val stores: OpenWorkspaces,
    private val registry: WorkspaceRegistry,
    private val service: SettingsService,
) : SettingsApi {
    override suspend fun get() = stores.withApp { service.get(it) }

    override suspend fun save(input: SettingsSaveInput) = registry.changing { service.save(it, input) }

    override suspend fun clearKey() = registry.changing { service.clearKey() }

    override suspend fun setConsent(input: SetConsentInput) = registry.changing { service.setConsent(it, input) }

    override suspend fun getCost(input: CostInput) = stores.withApp { service.cost(it, input) }

    override suspend fun refreshModels() = registry.changing { service.refreshModels(it) }

    override suspend fun testConnection() = service.testConnection()
}
