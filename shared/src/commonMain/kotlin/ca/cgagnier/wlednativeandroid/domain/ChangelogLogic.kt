package ca.cgagnier.wlednativeandroid.domain

import co.touchlab.kermit.Logger
import io.github.z4kn4fein.semver.toVersion
import io.github.z4kn4fein.semver.toVersionOrNull
import io.github.z4kn4fein.semver.Version as SemVersion

private const val TAG = "ChangelogLogic"
private val logger = Logger.withTag(TAG)

data class VersionChangelog(
    val version: String,
    val content: String,
    val isDev: Boolean = false,
    val isMinor: Boolean = false,
)

class ChangelogSource(val listFilenames: () -> List<String>, val readContent: (filename: String) -> String?)

object ChangelogLogic {
    private const val MARKDOWN_EXTENSION = ".md"
    private const val DEV_VERSION_KEY = "dev"
    private const val DEFAULT_LANGUAGE_CODE = "en"
    private const val FRONTMATTER_DELIMITER = "---"
    private const val FRONTMATTER_MINOR_KEY = "minor"
    private const val UTF8_BOM = "\uFEFF"
    private const val MIN_LANGUAGE_CODE_LENGTH = 2
    private const val MAX_LANGUAGE_CODE_LENGTH = 3
    private val DEFAULT_VERSION = "0.0.0".toVersion(strict = false)
    private val DEV_VERSION = "999.0.0".toVersion(strict = false)

    fun getChangelog(
        lastSeenVersionStr: String,
        currentVersionStr: String,
        isDebugBuild: Boolean = false,
        languageCode: String = DEFAULT_LANGUAGE_CODE,
        source: ChangelogSource,
    ): List<VersionChangelog> {
        val lastSeenVersion = parseSemverSafe(lastSeenVersionStr) ?: DEFAULT_VERSION
        val currentVersion = parseSemverSafe(currentVersionStr) ?: return emptyList()
        val normalizedLanguage = normalizeLanguageCode(languageCode)

        val validChangelogs = getValidChangelogs(
            filenames = source.listFilenames(),
            lastSeenVersion = lastSeenVersion,
            currentVersion = currentVersion,
            isDebugBuild = isDebugBuild,
        )
        if (validChangelogs.isEmpty()) {
            return emptyList()
        }

        return buildChangelogEntries(validChangelogs, normalizedLanguage, source.readContent)
    }

    internal fun normalizeLanguageCode(languageCode: String): String {
        val primarySubtag = languageCode
            .trim()
            .split('-', '_')
            .firstOrNull()
            ?.lowercase()
            .orEmpty()
        return if (isLanguageSubtag(primarySubtag)) primarySubtag else DEFAULT_LANGUAGE_CODE
    }

    private fun isLanguageSubtag(subtag: String): Boolean =
        subtag.length in MIN_LANGUAGE_CODE_LENGTH..MAX_LANGUAGE_CODE_LENGTH &&
            subtag.all { it in 'a'..'z' || it in 'A'..'Z' }

    private fun parseSemverSafe(versionStr: String): SemVersion? {
        val parsed = versionStr.toVersionOrNull(strict = false)
        if (parsed == null) {
            logger.d { "Invalid version string: $versionStr" }
        }
        return parsed
    }

    private fun getValidChangelogs(
        filenames: List<String>,
        lastSeenVersion: SemVersion,
        currentVersion: SemVersion,
        isDebugBuild: Boolean,
    ): List<ChangelogFile> {
        val shouldIncludeDev = isDebugBuild ||
            currentVersion.preRelease?.contains("beta", ignoreCase = true) == true

        return filenames.mapNotNull { filename ->
            parseChangelogFilename(
                filename = filename,
                lastSeenVersion = lastSeenVersion,
                currentVersion = currentVersion,
                shouldIncludeDev = shouldIncludeDev,
            )
        }
    }

    private fun parseChangelogFilename(
        filename: String,
        lastSeenVersion: SemVersion,
        currentVersion: SemVersion,
        shouldIncludeDev: Boolean,
    ): ChangelogFile? {
        if (!filename.endsWith(MARKDOWN_EXTENSION, ignoreCase = true) ||
            filename.equals("README.md", ignoreCase = true)
        ) {
            return null
        }

        val stem = filename.dropLast(MARKDOWN_EXTENSION.length)
        val lastDotIndex = stem.lastIndexOf('.')
        val potentialLanguage = if (lastDotIndex > 0) stem.substring(lastDotIndex + 1) else ""
        val hasLanguageSuffix = isLanguageSubtag(potentialLanguage)

        val versionPart = if (hasLanguageSuffix) stem.substring(0, lastDotIndex) else stem
        val fileLanguage = if (hasLanguageSuffix) potentialLanguage.lowercase() else null

        if (versionPart.equals(DEV_VERSION_KEY, ignoreCase = true)) {
            return if (shouldIncludeDev) {
                ChangelogFile(
                    fileVersion = DEV_VERSION,
                    filename = filename,
                    language = fileLanguage,
                    isDev = true,
                )
            } else {
                null
            }
        }

        val fileVersion = parseSemverSafe(versionPart)
        if (fileVersion == null ||
            fileVersion <= lastSeenVersion ||
            fileVersion > currentVersion
        ) {
            return null
        }

        return ChangelogFile(
            fileVersion = fileVersion,
            filename = filename,
            language = fileLanguage,
        )
    }

    private fun buildChangelogEntries(
        validChangelogs: List<ChangelogFile>,
        normalizedLanguage: String,
        readContent: (filename: String) -> String?,
    ): List<VersionChangelog> = validChangelogs
        .groupBy { it.isDev to it.fileVersion }
        .entries
        .sortedByDescending { (_, files) -> files.first().fileVersion }
        .mapNotNull { (_, filesForVersion) ->
            val defaultEnglish = defaultEnglishFiles(filesForVersion)
            val candidates = selectCandidatesByLanguage(filesForVersion, defaultEnglish, normalizedLanguage)
            val parsedCache = mutableMapOf<String, ParsedChangelog?>()
            fun readParsed(file: ChangelogFile): ParsedChangelog? = if (file.filename in parsedCache) {
                parsedCache[file.filename]
            } else {
                readContent(file.filename)?.let(::parseFrontmatter).also { parsedCache[file.filename] = it }
            }

            val resolved = candidates.firstNotNullOfOrNull { candidate ->
                readParsed(candidate)?.takeIf { it.content.isNotEmpty() }
            } ?: return@mapNotNull null

            val isMinor = defaultEnglish.firstNotNullOfOrNull(::readParsed)?.isMinor ?: resolved.isMinor
            val representative = filesForVersion.first()
            VersionChangelog(
                version = if (representative.isDev) DEV_VERSION_KEY else representative.fileVersion.toString(),
                content = resolved.content,
                isDev = representative.isDev,
                isMinor = isMinor,
            )
        }

    private fun defaultEnglishFiles(filesForVersion: List<ChangelogFile>): List<ChangelogFile> = filesForVersion
        .filter { it.language == null || it.language == DEFAULT_LANGUAGE_CODE }
        .sortedBy { it.language != null }

    private fun selectCandidatesByLanguage(
        filesForVersion: List<ChangelogFile>,
        defaultEnglish: List<ChangelogFile>,
        normalizedLanguage: String,
    ): List<ChangelogFile> {
        val localized = if (normalizedLanguage != DEFAULT_LANGUAGE_CODE) {
            filesForVersion.filter { it.language == normalizedLanguage }
        } else {
            emptyList()
        }
        return localized + defaultEnglish
    }

    private fun parseFrontmatter(raw: String): ParsedChangelog {
        val withoutBom = raw.removePrefix(UTF8_BOM)
        val lines = withoutBom.lines()
        val closingIndex = if (lines.firstOrNull()?.trimEnd(' ', '\t') == FRONTMATTER_DELIMITER) {
            lines.drop(1).indexOfFirst { it.trimEnd(' ', '\t') == FRONTMATTER_DELIMITER }
        } else {
            -1
        }
        if (closingIndex < 0) {
            return ParsedChangelog(content = withoutBom.trim(), isMinor = false)
        }

        val isMinor = lines.subList(1, closingIndex + 1).any(::isMinorFrontmatterLine)
        val body = lines.drop(closingIndex + 2).joinToString("\n").trim()
        return ParsedChangelog(content = body, isMinor = isMinor)
    }

    private fun isMinorFrontmatterLine(line: String): Boolean {
        val colonIndex = line.indexOf(':')
        if (colonIndex <= 0) return false
        val key = line.substring(0, colonIndex).trim()
        val value = line.substring(colonIndex + 1).trim()
        return key.equals(FRONTMATTER_MINOR_KEY, ignoreCase = true) &&
            value.equals("true", ignoreCase = true)
    }

    private data class ParsedChangelog(val content: String, val isMinor: Boolean)

    private data class ChangelogFile(
        val fileVersion: SemVersion,
        val filename: String,
        val language: String? = null,
        val isDev: Boolean = false,
    )
}
