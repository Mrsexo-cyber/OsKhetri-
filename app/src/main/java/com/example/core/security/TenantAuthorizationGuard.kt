package com.example.core.security

import com.example.data.local.AuditEventEntity
import com.example.data.local.PermissionKey
import com.example.data.local.RbacShopDao
import com.example.data.local.RoleCode
import com.example.data.local.TenantOperationsDao

class AuthorizationException(message: String) : SecurityException(message)

data class AuthorizedTenantContext(
  val userId: String,
  val shopId: String,
  val roleCode: RoleCode,
  val permissions: Set<String>,
)

/**
 * Server-style tenant isolation & RBAC authorization guard.
 * Every tenant read/write/export checks active shop membership and role permissions.
 */
class TenantAuthorizationGuard(
  private val rbacShopDao: RbacShopDao,
  private val tenantDao: TenantOperationsDao,
) {
  suspend fun authorize(
    userId: String,
    shopId: String,
    requiredPermission: PermissionKey? = null,
  ): AuthorizedTenantContext {
    if (userId.isBlank() || shopId.isBlank()) {
      throw AuthorizationException("Missing user or store context.")
    }
    val membership = rbacShopDao.findActiveMembership(shopId = shopId, userId = userId)
    if (membership == null || !membership.isActive) {
      logDenied(userId, shopId, requiredPermission?.key ?: "tenant:access", "No active shop membership")
      throw AuthorizationException("Access denied: you are not an active member of this store.")
    }

    val permissions = rbacShopDao.getPermissionKeysForRole(membership.roleId).toSet()
    if (requiredPermission != null && requiredPermission.key !in permissions) {
      logDenied(userId, shopId, requiredPermission.key, "Missing permission ${requiredPermission.key}")
      throw AuthorizationException("Permission denied: ${requiredPermission.key} requires higher privileges.")
    }

    val roleCode = when (membership.roleId) {
      "role_owner" -> RoleCode.OWNER
      "role_manager" -> RoleCode.MANAGER
      else -> RoleCode.CASHIER
    }
    return AuthorizedTenantContext(
      userId = userId,
      shopId = shopId,
      roleCode = roleCode,
      permissions = permissions,
    )
  }

  private suspend fun logDenied(
    userId: String,
    shopId: String,
    action: String,
    reason: String,
  ) {
    runCatching {
      tenantDao.insertAuditEvent(
        AuditEventEntity(
          id = IdGenerator.newUuid(),
          shopId = shopId,
          actorUserId = userId,
          action = "AUTHORIZATION_DENIED",
          entityType = "permission",
          entityId = action,
          summary = reason,
          createdAt = System.currentTimeMillis(),
        ),
      )
    }
  }
}
