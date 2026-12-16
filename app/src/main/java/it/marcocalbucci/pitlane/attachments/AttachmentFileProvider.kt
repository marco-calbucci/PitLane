package it.marcocalbucci.pitlane.attachments

import androidx.core.content.FileProvider

/**
 * Lends the stored attachments to other apps, read only. A class of its own because the manifest
 * cannot declare the same provider class twice (the other one serves the camera).
 */
class AttachmentFileProvider : FileProvider()
