package dev.klarheit.launcher.model

/**
 * Identity of one launchable activity in one Android profile.
 *
 * [userSerial] is the serial number, not a `UserHandle`: the handle is resolved
 * at runtime and is never persisted.
 */
data class AppKey(
    val packageName: String,
    val className: String,
    val userSerial: Long,
) {
    init {
        require(packageName.isNotBlank()) { "packageName must not be blank" }
        require(PACKAGE_NAME.matches(packageName)) { "packageName is not a valid package name: $packageName" }
        require(className.isNotBlank()) { "className must not be blank" }
        require(userSerial >= 0) { "userSerial must be >= 0" }
    }

    val stableId: String get() = "$packageName/$className#$userSerial"

    companion object {
        private val PACKAGE_NAME = Regex("^[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+$")
    }
}
