package ua.vadimoss.ipcamsviewer.data.security

interface CredentialsStore {
    fun savePassword(ref: String, password: String)

    fun getPassword(ref: String?): String?

    fun deletePassword(ref: String?)
}

