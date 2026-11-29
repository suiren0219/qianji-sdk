package com.qianji.sdk.autorecord;

import java.util.Objects;

/**
 * An immutable text-node snapshot supplied by the caller. No accessibility service
 * or Android object is needed. Package names and text are data, not caller identity.
 */
public final class AutoRecordNode {
    private final String className;
    private final String viewId;
    private final String text;
    private final String contentDescription;
    private final int depth;
    private final int index;
    private final String packageName;

    /**
     * Creates a node with at least one nonblank text or content-description value.
     * Class name and view ID must be nonnull, but may be empty when unavailable.
     * Depth is in [0, 64]; index is the caller's original traversal index in [0, 65535].
     * The constructor preserves text and indices without trimming or renumbering.
     *
     * @throws IllegalArgumentException if any field violates the snapshot limits
     */
    public AutoRecordNode(String className, String viewId, String text,
            String contentDescription, int depth, int index, String packageName) {
        if (className == null) {
            throw AutoRecordChecks.invalid("nodeClassNames", "required");
        }
        if (viewId == null) {
            throw AutoRecordChecks.invalid("nodeViewIds", "required");
        }
        this.className = AutoRecordChecks.text("nodeClassNames", className, 256, false);
        this.viewId = AutoRecordChecks.text("nodeViewIds", viewId, 512, false);
        this.text = AutoRecordChecks.text("nodeTexts", text, 4096, false);
        this.contentDescription = AutoRecordChecks.text(
                "nodeContentDescriptions", contentDescription, 4096, false);
        if ((text == null || text.trim().isEmpty())
                && (contentDescription == null || contentDescription.trim().isEmpty())) {
            throw AutoRecordChecks.invalid("nodes", "text or content description required");
        }
        if (depth < 0 || depth > 64) {
            throw AutoRecordChecks.invalid("nodeDepths", "out of range");
        }
        if (index < 0 || index > 65535) {
            throw AutoRecordChecks.invalid("nodeIndices", "out of range");
        }
        this.depth = depth;
        this.index = index;
        this.packageName = AutoRecordChecks.text("nodePackageNames", packageName, 255, false);
    }

    public String getClassName() { return className; }
    public String getViewId() { return viewId; }
    public String getText() { return text; }
    public String getContentDescription() { return contentDescription; }
    public int getDepth() { return depth; }
    public int getIndex() { return index; }
    public String getPackageName() { return packageName; }

    int addTextLength(int total) {
        total = AutoRecordChecks.addText(total, className);
        total = AutoRecordChecks.addText(total, viewId);
        total = AutoRecordChecks.addText(total, text);
        total = AutoRecordChecks.addText(total, contentDescription);
        return AutoRecordChecks.addText(total, packageName);
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) { return true; }
        if (!(other instanceof AutoRecordNode)) { return false; }
        AutoRecordNode node = (AutoRecordNode) other;
        return depth == node.depth && index == node.index
                && className.equals(node.className) && viewId.equals(node.viewId)
                && Objects.equals(text, node.text)
                && Objects.equals(contentDescription, node.contentDescription)
                && Objects.equals(packageName, node.packageName);
    }

    @Override
    public int hashCode() {
        return Objects.hash(className, viewId, text, contentDescription, depth, index, packageName);
    }

    /** Omits caller text to avoid accidentally logging bill or screen content. */
    @Override
    public String toString() {
        return "AutoRecordNode{depth=" + depth + ", index=" + index + "}";
    }
}
