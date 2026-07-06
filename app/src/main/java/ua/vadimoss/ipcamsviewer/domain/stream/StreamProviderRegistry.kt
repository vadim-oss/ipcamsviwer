package ua.vadimoss.ipcamsviewer.domain.stream

import ua.vadimoss.ipcamsviewer.domain.model.StreamProviderType

class StreamProviderRegistry(
    providers: Set<StreamProvider>,
) {
    private val providersByType = providers.associateBy { it.type }

    fun get(type: StreamProviderType): StreamProvider =
        providersByType[type] ?: error("No stream provider registered for $type")
}

