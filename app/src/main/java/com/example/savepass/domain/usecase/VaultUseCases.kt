package com.example.savepass.domain.usecase

import com.example.savepass.domain.model.VaultEntry
import com.example.savepass.domain.repository.VaultRepository
import com.example.savepass.domain.security.GeneratorOptions
import com.example.savepass.domain.security.PasswordGenerator
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow

/** Live stream of active (non-deleted) records. */
class ObserveEntriesUseCase @Inject constructor(
    private val repository: VaultRepository,
) {
    operator fun invoke(): Flow<List<VaultEntry>> = repository.observeActiveEntries()
}

class GetEntryUseCase @Inject constructor(
    private val repository: VaultRepository,
) {
    suspend operator fun invoke(id: String): VaultEntry? = repository.getEntry(id)
}

class SaveEntryUseCase @Inject constructor(
    private val repository: VaultRepository,
) {
    suspend operator fun invoke(entry: VaultEntry): Result<Unit> = repository.save(entry)
}

class DeleteEntryUseCase @Inject constructor(
    private val repository: VaultRepository,
) {
    suspend operator fun invoke(id: String): Result<Unit> = repository.softDelete(id)
}

/** Strong password generation for the editor and the auto-suggest flow. */
class GeneratePasswordUseCase @Inject constructor() {
    operator fun invoke(options: GeneratorOptions): String = PasswordGenerator.generate(options)
}
