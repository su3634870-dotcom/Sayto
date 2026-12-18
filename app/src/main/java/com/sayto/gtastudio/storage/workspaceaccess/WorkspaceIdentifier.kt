package com.sayto.gtastudio.storage.workspaceaccess

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.sayto.gtastudio.core.constants.AppConstants
import com.sayto.gtastudio.core.utilities.FormatUtils
import com.sayto.gtastudio.domain.interfaces.CompatibilityChecker
import com.sayto.gtastudio.domain.models.CompatibilityVerdict
import com.sayto.gtastudio.domain.models.DiagnosticStatus
import com.sayto.gtastudio.domain.models.GameCompatibilityDiagnostics
import com.sayto.gtastudio.domain.models.GamePackageType
import com.sayto.gtastudio.domain.models.RequiredFileStatus
import com.sayto.gtastudio.domain.models.RequiredGameFileCheck
import com.sayto.gtastudio.domain.models.WorkspaceAnalysis
import com.sayto.gtastudio.domain.models.WorkspaceInfo
import com.sayto.gtastudio.domain.models.WorkspaceStatus
import com.sayto.gtastudio.storage.documentpicker.SafDocumentHelper
import com.sayto.gtastudio.storage.documentpicker.SafNode

class WorkspaceIdentifier(
    private val context: Context,
    private val safHelper: SafDocumentHelper
) : CompatibilityChecker {

    fun analyzeWorkspaceTree(treeUri: Uri, folderName: String): WorkspaceAnalysis {
        val topNodes = safHelper.listChildren(treeUri)
        val packageFromUriOrName = detectPackageFromString(treeUri.toString(), folderName)

        // If the user selected a package root containing "files/", also inspect "files/" children safely
        val filesSubfolder = topNodes.firstOrNull { it.isDirectory && it.name.equals("files", ignoreCase = true) }
        val effectiveNodes = if (filesSubfolder != null) {
            safHelper.listChildren(filesSubfolder.uri)
        } else {
            topNodes
        }

        val allInspectedNodes = (topNodes + effectiveNodes).distinctBy { it.documentId }
        val hasModLoader = allInspectedNodes.any {
            it.isDirectory && it.name.equals("modloader", ignoreCase = true)
        }

        val configFiles = mutableListOf<String>()
        val archiveFiles = mutableListOf<String>()

        collectNotableFiles(allInspectedNodes, configFiles, archiveFiles)

        // Inspect standard data/ and models/ or texdb/ one level deeper if present (bounded, no deep recursion)
        for (dirName in listOf("data", "models", "texdb")) {
            val dirNode = allInspectedNodes.firstOrNull { it.isDirectory && it.name.equals(dirName, ignoreCase = true) }
            if (dirNode != null) {
                val subNodes = safHelper.listChildren(dirNode.uri)
                collectNotableFiles(subNodes, configFiles, archiveFiles)
            }
        }

        val resolvedPackage = if (packageFromUriOrName != GamePackageType.UNIDENTIFIED) {
            packageFromUriOrName
        } else {
            detectInstalledPackage() ?: GamePackageType.UNIDENTIFIED
        }

        return WorkspaceAnalysis(
            scannedAtMillis = System.currentTimeMillis(),
            detectedPackage = resolvedPackage,
            detectedFolderCount = topNodes.count { it.isDirectory },
            detectedFileCount = topNodes.count { !it.isDirectory },
            hasModLoaderDirectory = hasModLoader,
            detectedConfigFiles = configFiles.distinct().sorted(),
            detectedArchiveFiles = archiveFiles.distinct().sorted(),
            sampleTopEntries = topNodes.take(20).map { with(safHelper) { it.toWorkspaceFileEntry() } },
            isAnalyzed = true
        )
    }

    fun inspectRequiredGameFiles(workspace: WorkspaceInfo?): List<RequiredGameFileCheck> {
        val treeUriString = workspace?.treeUriString
        val canReadWorkspace = workspace != null &&
            workspace.status == WorkspaceStatus.FOLDER_SELECTED &&
            treeUriString != null

        if (!canReadWorkspace) {
            return listOf(
                RequiredGameFileCheck("models", "dir", RequiredFileStatus.NOT_ACCESSIBLE),
                RequiredGameFileCheck("data", "dir", RequiredFileStatus.NOT_ACCESSIBLE),
                RequiredGameFileCheck("texdb", "dir", RequiredFileStatus.NOT_ACCESSIBLE),
                RequiredGameFileCheck("gta3.img", "file", RequiredFileStatus.NOT_ACCESSIBLE),
                RequiredGameFileCheck("vehicles.ide", "file", RequiredFileStatus.NOT_ACCESSIBLE),
                RequiredGameFileCheck("handling.cfg", "file", RequiredFileStatus.NOT_ACCESSIBLE)
            )
        }

        val treeUri = Uri.parse(treeUriString)
        val topNodes = safHelper.listChildren(treeUri)
        val filesDir = topNodes.firstOrNull { it.isDirectory && it.name.equals("files", ignoreCase = true) }
        val baseNodes = if (filesDir != null) safHelper.listChildren(filesDir.uri) else topNodes
        val basePrefix = if (filesDir != null) "${workspace.folderName ?: "root"}/files" else (workspace.folderName ?: "root")

        val modelsDir = baseNodes.firstOrNull { it.isDirectory && it.name.equals("models", ignoreCase = true) }
        val dataDir = baseNodes.firstOrNull { it.isDirectory && it.name.equals("data", ignoreCase = true) }
        val texdbDir = baseNodes.firstOrNull { it.isDirectory && it.name.equals("texdb", ignoreCase = true) }

        val modelsChildren = modelsDir?.let { safHelper.listChildren(it.uri) }.orEmpty()
        val dataChildren = dataDir?.let { safHelper.listChildren(it.uri) }.orEmpty()
        val texdbChildren = texdbDir?.let { safHelper.listChildren(it.uri) }.orEmpty()

        val gta3Node = baseNodes.firstOrNull { !it.isDirectory && it.name.equals("gta3.img", ignoreCase = true) }
            ?: modelsChildren.firstOrNull { !it.isDirectory && it.name.equals("gta3.img", ignoreCase = true) }
            ?: texdbChildren.firstOrNull { !it.isDirectory && it.name.equals("gta3.img", ignoreCase = true) }

        val vehiclesIdeNode = baseNodes.firstOrNull { !it.isDirectory && it.name.equals("vehicles.ide", ignoreCase = true) }
            ?: dataChildren.firstOrNull { !it.isDirectory && it.name.equals("vehicles.ide", ignoreCase = true) }

        val handlingCfgNode = baseNodes.firstOrNull { !it.isDirectory && it.name.equals("handling.cfg", ignoreCase = true) }
            ?: dataChildren.firstOrNull { !it.isDirectory && it.name.equals("handling.cfg", ignoreCase = true) }

        return listOf(
            RequiredGameFileCheck(
                fileName = "models",
                expectedKind = "dir",
                status = if (modelsDir != null) RequiredFileStatus.FOUND else RequiredFileStatus.MISSING,
                resolvedPath = modelsDir?.let { "$basePrefix/${it.name}" }
            ),
            RequiredGameFileCheck(
                fileName = "data",
                expectedKind = "dir",
                status = if (dataDir != null) RequiredFileStatus.FOUND else RequiredFileStatus.MISSING,
                resolvedPath = dataDir?.let { "$basePrefix/${it.name}" }
            ),
            RequiredGameFileCheck(
                fileName = "texdb",
                expectedKind = "dir",
                status = if (texdbDir != null) RequiredFileStatus.FOUND else RequiredFileStatus.MISSING,
                resolvedPath = texdbDir?.let { "$basePrefix/${it.name}" }
            ),
            RequiredGameFileCheck(
                fileName = "gta3.img",
                expectedKind = "file",
                status = if (gta3Node != null) RequiredFileStatus.FOUND else RequiredFileStatus.MISSING,
                resolvedPath = gta3Node?.let { "$basePrefix/.../${it.name}" },
                sizeBytes = gta3Node?.sizeBytes
            ),
            RequiredGameFileCheck(
                fileName = "vehicles.ide",
                expectedKind = "file",
                status = if (vehiclesIdeNode != null) RequiredFileStatus.FOUND else RequiredFileStatus.MISSING,
                resolvedPath = vehiclesIdeNode?.let { "$basePrefix/.../${it.name}" },
                sizeBytes = vehiclesIdeNode?.sizeBytes
            ),
            RequiredGameFileCheck(
                fileName = "handling.cfg",
                expectedKind = "file",
                status = if (handlingCfgNode != null) RequiredFileStatus.FOUND else RequiredFileStatus.MISSING,
                resolvedPath = handlingCfgNode?.let { "$basePrefix/.../${it.name}" },
                sizeBytes = handlingCfgNode?.sizeBytes
            )
        )
    }

    override suspend fun evaluateCompatibility(workspace: WorkspaceInfo?): GameCompatibilityDiagnostics {
        val deviceAbis = Build.SUPPORTED_ABIS?.toList().orEmpty()
        val isArm64 = deviceAbis.any { it.equals("arm64-v8a", ignoreCase = true) }

        val installedRockstar = queryInstalledPackageInfo(AppConstants.PACKAGE_ROCKSTAR_GTASA)
        val installedSayto = queryInstalledPackageInfo(AppConstants.PACKAGE_SAYTO_GTASA)
        val chosenPackageInfo = installedSayto ?: installedRockstar

        val workspacePkg = workspace?.analysis?.detectedPackage
        val detectedPkgId = when {
            chosenPackageInfo != null -> chosenPackageInfo.packageName
            workspacePkg != null && workspacePkg != GamePackageType.UNIDENTIFIED -> workspacePkg.packageId
            workspace?.treeUriString != null -> detectPackageFromString(workspace.treeUriString, workspace.folderName ?: "").packageId
            else -> null
        }

        val installedVersion = chosenPackageInfo?.versionName
        val is210Match = installedVersion?.startsWith("2.10")

        val requiredChecks = inspectRequiredGameFiles(workspace)
        val foundCount = requiredChecks.count { it.status == RequiredFileStatus.FOUND }

        val structureSummary = when {
            workspace == null || workspace.status == WorkspaceStatus.NO_FOLDER_SELECTED -> "No workspace selected"
            workspace.status != WorkspaceStatus.FOLDER_SELECTED -> "Workspace inaccessible"
            else -> "$foundCount/${requiredChecks.size} core items detected"
        }

        val verdict: CompatibilityVerdict
        val status: DiagnosticStatus
        when {
            !isArm64 && deviceAbis.isNotEmpty() -> {
                verdict = CompatibilityVerdict.UNSUPPORTED
                status = DiagnosticStatus.FAILED
            }
            installedVersion != null && is210Match == false -> {
                verdict = CompatibilityVerdict.UNSUPPORTED
                status = DiagnosticStatus.WARNING
            }
            (is210Match == true || detectedPkgId != null) && foundCount >= 2 && isArm64 -> {
                verdict = CompatibilityVerdict.COMPATIBLE
                status = DiagnosticStatus.PASSED
            }
            workspace?.status == WorkspaceStatus.FOLDER_SELECTED && foundCount >= 3 && isArm64 -> {
                verdict = CompatibilityVerdict.COMPATIBLE
                status = DiagnosticStatus.PASSED
            }
            else -> {
                verdict = CompatibilityVerdict.UNKNOWN
                status = DiagnosticStatus.UNKNOWN
            }
        }

        return GameCompatibilityDiagnostics(
            verdict = verdict,
            status = status,
            detectedPackageId = detectedPkgId,
            installedPackageVersion = installedVersion,
            isAndroid210TargetMatch = is210Match,
            isArm64Device = isArm64,
            deviceAbis = deviceAbis,
            detectedStructureSummary = structureSummary
        )
    }

    private fun detectPackageFromString(uriString: String, folderName: String): GamePackageType {
        val combined = "$uriString $folderName".lowercase()
        return when {
            combined.contains(AppConstants.PACKAGE_SAYTO_GTASA) -> GamePackageType.SAYTO_CUSTOM
            combined.contains(AppConstants.PACKAGE_ROCKSTAR_GTASA) -> GamePackageType.ROCKSTAR_OFFICIAL
            else -> GamePackageType.UNIDENTIFIED
        }
    }

    private fun detectInstalledPackage(): GamePackageType? {
        if (queryInstalledPackageInfo(AppConstants.PACKAGE_SAYTO_GTASA) != null) {
            return GamePackageType.SAYTO_CUSTOM
        }
        if (queryInstalledPackageInfo(AppConstants.PACKAGE_ROCKSTAR_GTASA) != null) {
            return GamePackageType.ROCKSTAR_OFFICIAL
        }
        return null
    }

    private fun queryInstalledPackageInfo(packageName: String): PackageInfo? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(packageName, 0)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun collectNotableFiles(
        nodes: List<SafNode>,
        configFiles: MutableList<String>,
        archiveFiles: MutableList<String>
    ) {
        for (node in nodes) {
            if (node.isDirectory) continue
            val lower = node.name.lowercase()
            val ext = FormatUtils.extractExtension(lower)
            if (lower in AppConstants.CONFIG_FILES) {
                configFiles += node.name
            }
            if (ext in AppConstants.ARCHIVE_EXTENSIONS) {
                archiveFiles += node.name
            }
        }
    }
}
