package dev.kloakd.sdk.errors;

import java.util.Map;

/**
 * A browser-session step that pays or deletes: a person must approve it first
 * in the Kloakd dashboard (Browser sessions). Send the same step again with
 * {@code approval_id} = {@link #getApprovalId()} once approved.
 */
public class ApprovalRequiredException extends BrowserStepException {
    private final String approvalId;
    private final Map<String, Object> approval;

    public ApprovalRequiredException(Map<String, Object> approval, Map<String, Object> page) {
        super(message(approval), "needs_approval", page);
        this.approval = approval;
        this.approvalId = String.valueOf(approval.get("approval_id"));
    }

    private static String message(Map<String, Object> approval) {
        Object kind = approval.get("kind");
        return (kind == null || kind.toString().isEmpty() ? "this step" : kind)
                + " needs a person's approval in the Kloakd dashboard (approval "
                + approval.get("approval_id") + ")";
    }

    public String getApprovalId() {
        return approvalId;
    }

    /** The API's needs_approval object (approval_id, kind, ...). */
    public Map<String, Object> getApproval() {
        return approval;
    }
}
