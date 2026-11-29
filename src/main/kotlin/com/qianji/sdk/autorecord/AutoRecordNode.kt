package com.qianji.sdk.autorecord

import java.util.Objects

/**
 * An immutable text-node snapshot supplied by the caller. No accessibility service
 * or Android object is needed. Package names and text are data, not caller identity.
 */
class AutoRecordNode(
    className: String?,
    viewId: String?,
    text: String?,
    contentDescription: String?,
    depth: Int,
    index: Int,
    packageName: String?
) {
    private val className: String
    private val viewId: String
    private val text: String?
    private val contentDescription: String?
    private val depth: Int
    private val index: Int
    private val packageName: String?

    /**
     * Requires at least one nonblank text or content-description value. Class name
     * and view ID must be nonnull, but may be empty when unavailable. Depth is in
     * 0..64; index is the caller's original traversal index in 0..65535. Text and
     * indices are preserved without trimming or renumbering.
     *
     * @throws IllegalArgumentException if any field violates the snapshot limits
     */
    init {
        if (className == null) {
            throw AutoRecordChecks.invalid("nodeClassNames", "required")
        }
        if (viewId == null) {
            throw AutoRecordChecks.invalid("nodeViewIds", "required")
        }
        this.className = AutoRecordChecks.text("nodeClassNames", className, 256, false)!!
        this.viewId = AutoRecordChecks.text("nodeViewIds", viewId, 512, false)!!
        this.text = AutoRecordChecks.text("nodeTexts", text, 4096, false)
        this.contentDescription = AutoRecordChecks.text(
            "nodeContentDescriptions", contentDescription, 4096, false
        )
        if ((text == null || text.trim { it <= ' ' }.isEmpty())
            && (contentDescription == null || contentDescription.trim { it <= ' ' }.isEmpty())
        ) {
            throw AutoRecordChecks.invalid("nodes", "text or content description required")
        }
        if (depth < 0 || depth > 64) {
            throw AutoRecordChecks.invalid("nodeDepths", "out of range")
        }
        if (index < 0 || index > 65535) {
            throw AutoRecordChecks.invalid("nodeIndices", "out of range")
        }
        this.depth = depth
        this.index = index
        this.packageName = AutoRecordChecks.text("nodePackageNames", packageName, 255, false)
    }

    fun getClassName(): String = className
    fun getViewId(): String = viewId
    fun getText(): String? = text
    fun getContentDescription(): String? = contentDescription
    fun getDepth(): Int = depth
    fun getIndex(): Int = index
    fun getPackageName(): String? = packageName

    @JvmSynthetic
    internal fun addTextLength(total: Int): Int {
        var length = AutoRecordChecks.addText(total, className)
        length = AutoRecordChecks.addText(length, viewId)
        length = AutoRecordChecks.addText(length, text)
        length = AutoRecordChecks.addText(length, contentDescription)
        return AutoRecordChecks.addText(length, packageName)
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AutoRecordNode) return false
        return depth == other.depth && index == other.index
            && className == other.className && viewId == other.viewId
            && text == other.text && contentDescription == other.contentDescription
            && packageName == other.packageName
    }

    override fun hashCode(): Int =
        Objects.hash(className, viewId, text, contentDescription, depth, index, packageName)

    /** Omits caller text to avoid accidentally logging bill or screen content. */
    override fun toString(): String = "AutoRecordNode{depth=$depth, index=$index}"
}
