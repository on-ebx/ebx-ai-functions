package com.on.ebx.aifunctions;

import java.util.function.Supplier;

import jakarta.servlet.annotation.WebListener;

import com.onwbp.base.text.UserMessage;
import com.orchestranetworks.module.ModuleContextOnRepositoryStartup;
import com.orchestranetworks.module.ModuleRegistrationListener;
import com.orchestranetworks.module.ModuleServiceRegistrationContext;
import com.orchestranetworks.schema.Path;
import com.orchestranetworks.service.OperationException;
import com.orchestranetworks.service.ServiceKey;
import com.orchestranetworks.ui.selection.RecordEntitySelection;
import com.orchestranetworks.userservice.UserService;
import com.orchestranetworks.userservice.declaration.ActivationContextOnRecord;
import com.orchestranetworks.userservice.declaration.UserServiceDeclaration;
import com.orchestranetworks.userservice.declaration.UserServicePropertiesDefinitionContext;
import com.orchestranetworks.userservice.declaration.WebComponentDeclarationContext;
import com.orchestranetworks.userservice.permission.UserServicePermission;

/**
 * Registration of the ebx-ai-functions module. At repository startup (or when the module is deployed into a running
 * EBX) the AIFunctions dataspace is created with the library and demo datasets, and the function pack is seeded.
 * The AI Assistant functions of the demo model are declared in AIFunctionDemo_@assistant.xml, next to its XSD:
 * EBX reads them itself, the module does not write into any other model.
 * <p>
 * Services, offered only on the library dataset: "Use on a table" and "Evaluate" on a function, "Preview and export"
 * on a binding.
 */
@WebListener
public final class AIFunctionsModuleRegistration extends ModuleRegistrationListener
{
	/** The "AI Functions" submenu of the Actions menus, like the Connectors and Layout Designer groups. */
	public static final com.orchestranetworks.service.ServiceGroupKey SERVICE_GROUP = com.orchestranetworks.service.ServiceGroupKey
		.forServiceGroupInModule(AIFunctionsPaths.MODULE_NAME, "AIFunctions");

	@Override
	public void handleRepositoryStartup(final ModuleContextOnRepositoryStartup pContext) throws OperationException
	{
		super.handleRepositoryStartup(pContext);
		// kernel.log and <EBX home>/ai-functions/ai-functions.log (see ModuleLog)
		final com.orchestranetworks.service.LoggingCategory log = ModuleLog.get();
		log.info("[ai-functions] module " + AIFunctionsPaths.VERSION + " starting");
		AIFunctionsInstaller.install(pContext.getRepository(), pContext.createSystemUserSession("ai-functions"), pContext.getModuleName(), log);
		Evaluator.install(pContext.createSystemUserSession("ai-functions-evaluation"));
	}

	@Override
	public void handleServiceRegistration(final ModuleServiceRegistrationContext pContext)
	{
		super.handleServiceRegistration(pContext);
		// the group first, then the services that use it
		pContext.registerServiceGroup(AIFunctionsModuleRegistration.SERVICE_GROUP, UserMessage.createInfo("AI Functions"),
			UserMessage.createInfo("Test a function, use it on one of your tables, review and install it."));
		pContext.registerUserService(new OnRecord(pContext.getModuleName(), "UseOnTable", AIFunctionsPaths.FUNCTION, "Use on a table",
			"Choose a table and its fields, review, then install this function in the table's AI Assistant.", UseOnTableService::new));
		pContext.registerUserService(new OnRecord(pContext.getModuleName(), "Evaluate", AIFunctionsPaths.FUNCTION, "Test the function",
			"Run the function's tests on an AI model and see which answers are right.", EvaluateService::new));
		pContext.registerUserService(new OnRecord(pContext.getModuleName(), "PreviewExport", AIFunctionsPaths.BINDING, "Review and install",
			"See what the function does on this table, then install, update or remove it.", ExportService::new));
		pContext.registerUserService(new DocumentationService.Declaration(pContext.getModuleName()));
		pContext.registerUserService(new UninstallService.Declaration(pContext.getModuleName()));
	}

	@Override
	public void handleRepositoryShutdown()
	{
		Evaluator.shutdown();
		super.handleRepositoryShutdown();
	}

	@Override
	public void destroyBeforeUnregisterModule()
	{
		Evaluator.shutdown();
		super.destroyBeforeUnregisterModule();
	}

	/** A record service of the library dataset. */
	private static final class OnRecord implements UserServiceDeclaration.OnRecord
	{
		private final ServiceKey key;
		private final Path table;
		private final String label;
		private final String description;
		private final Supplier<UserService<RecordEntitySelection>> factory;

		OnRecord(final String pModule, final String pName, final Path pTable, final String pLabel, final String pDescription,
			final Supplier<UserService<RecordEntitySelection>> pFactory)
		{
			this.key = ServiceKey.forModuleServiceName(pModule, pName);
			this.table = pTable;
			this.label = pLabel;
			this.description = pDescription;
			this.factory = pFactory;
		}

		@Override
		public ServiceKey getServiceKey()
		{
			return this.key;
		}

		@Override
		public UserService<RecordEntitySelection> createUserService()
		{
			return this.factory.get();
		}

		@Override
		public void defineActivation(final ActivationContextOnRecord pContext)
		{
			pContext.includeAllDatasets();
			pContext.includeSchemaNodesMatching(this.table);
			pContext.setPermissionRule(pRule -> {
				final com.orchestranetworks.schema.SchemaLocation s = pRule.getEntitySelection().getDataset().getSchemaLocation();
				return !s.isPublication() && AIFunctionsPaths.MODULE_NAME.equals(s.getModuleName())
					&& AIFunctionsPaths.LIBRARY_MODEL.equals(s.getPathInModule()) ? UserServicePermission.getEnabled() : UserServicePermission.getDisabled();
			});
		}

		@Override
		public void defineProperties(final UserServicePropertiesDefinitionContext pContext)
		{
			pContext.setLabel(UserMessage.createInfo(this.label));
			pContext.setDescription(UserMessage.createInfo(this.description));
			pContext.setGroup(AIFunctionsModuleRegistration.SERVICE_GROUP);
		}

		@Override
		public void declareWebComponent(final WebComponentDeclarationContext pContext)
		{
			pContext.setAvailableAsToolbarAction(true);
		}
	}
}
