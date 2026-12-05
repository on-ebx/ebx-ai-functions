package com.on.ebx.aifunctions;

import java.util.ArrayList;
import java.util.List;

import com.onwbp.base.text.UserMessage;
import com.orchestranetworks.schema.Path;
import com.orchestranetworks.schema.SchemaExtensions;
import com.orchestranetworks.schema.SchemaExtensionsContext;
import com.orchestranetworks.service.AccessPermission;
import com.orchestranetworks.service.AccessRule;
import com.orchestranetworks.service.Role;
import com.orchestranetworks.service.Session;

/**
 * Who may change the AI function library: administrators and the "editor" roles (by default Data Steward, set with
 * {@code -Debx.aifunctions.editors=Steward,OtherRole}). Every other user reads it: they browse the functions, run tests
 * (the module records the runs itself) and see how a function would be used, but do not change functions or add them to
 * tables. Declared in the library's data model, so it holds on every instance with no setting in Administration; EBX
 * permissions still apply on top (the most restrictive wins).
 */
public final class LibraryAccess implements SchemaExtensions
{
	private static final String[] TABLES = { "Function", "Slot", "TestCase", "Binding", "EvaluationRun", "EvaluationResult" };

	private static final AccessRule RULE = (pRecord, pSession, pNode) -> LibraryAccess.mayEdit(pSession) ? AccessPermission.getReadWrite()
		: AccessPermission.getReadOnly(UserMessage.createInfo("Only a Data Steward or an administrator can change the AI function library."));

	@Override
	public void defineExtensions(final SchemaExtensionsContext pContext)
	{
		pContext.setAccessRuleOnNodeAndAllDescendants(Path.parse("/root"), false, LibraryAccess.RULE);
		for (final String table : LibraryAccess.TABLES)
		{
			pContext.setAccessRuleOnOccurrence(Path.parse("/root/" + table), LibraryAccess.RULE);
		}
	}

	/** Administrators and the editor roles. */
	static boolean mayEdit(final Session pSession)
	{
		if (pSession == null)
		{
			return true;
		}
		if (pSession.isUserInRole(Role.ADMINISTRATOR))
		{
			return true;
		}
		for (final String role : LibraryAccess.editorRoles())
		{
			if (pSession.isUserInRole(Role.forSpecificRole(role)))
			{
				return true;
			}
		}
		return false;
	}

	static List<String> editorRoles()
	{
		final List<String> roles = new ArrayList<>();
		for (final String r : System.getProperty("ebx.aifunctions.editors", "Steward").split(","))
		{
			if (!r.trim().isEmpty())
			{
				roles.add(r.trim());
			}
		}
		return roles;
	}
}
