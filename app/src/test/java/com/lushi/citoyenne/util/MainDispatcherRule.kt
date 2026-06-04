package com.lushi.citoyenne.util

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description

/**
 * Remplace le dispatcher `Main` par un [TestDispatcher] le temps du test, pour que
 * `viewModelScope.launch { … }` s'exécute de façon déterministe. Avec
 * [UnconfinedTestDispatcher], les coroutines lancées tournent immédiatement → après
 * l'appel d'une méthode du ViewModel, les LiveData sont déjà à jour.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule(
    private val dispatcher: TestDispatcher = UnconfinedTestDispatcher()
) : TestWatcher() {
    override fun starting(description: Description) {
        Dispatchers.setMain(dispatcher)
    }

    override fun finished(description: Description) {
        Dispatchers.resetMain()
    }
}
