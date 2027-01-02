package heizige.kk.khatkit.app.feature.automation.helper

import heizige.kk.khatkit.app.core.data.automation.ApprovalCategory
import heizige.kk.khatkit.app.core.data.automation.ApprovalPolicy
import heizige.kk.khatkit.bridge.ApprovalGate
import kotlinx.coroutines.runBlocking

/** Null means ask. A card's nested request never reads ambient grants from another caller. */
internal fun approvalDecision(policy: ApprovalPolicy, oneShot: Boolean, ambient: () -> Boolean): Boolean? = when {
    policy == ApprovalPolicy.DENY -> false
    oneShot -> null
    policy == ApprovalPolicy.ALLOW || ambient() -> true
    else -> null
}

/** 将 app 的授权管理器适配为 bridge 的同步审批闸门。 */
internal class BusApprovalHelper(
    private val manager: AutomationManager = AutomationManager,
    private val oneShot: Boolean = false,
) : ApprovalGate {
    override fun request(title: String, detail: String, category: String): Boolean {
        val resolved = ApprovalCategory.fromId(category) ?: if (oneShot) return false else ApprovalCategory.CARD_RUN
        return runBlocking { manager.requestApproval(title, detail, resolved, oneShot = oneShot) }
    }
}
