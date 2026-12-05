package com.on.ebx.aifunctions;

import java.util.Locale;

import com.onwbp.base.text.UserMessage;
import com.orchestranetworks.schema.SchemaLocation;
import com.orchestranetworks.service.ServiceKey;
import com.orchestranetworks.ui.selection.DatasetEntitySelection;
import com.orchestranetworks.userservice.UserService;
import com.orchestranetworks.userservice.UserServiceDisplayConfigurator;
import com.orchestranetworks.userservice.UserServiceEventOutcome;
import com.orchestranetworks.userservice.UserServiceObjectContextBuilder;
import com.orchestranetworks.userservice.UserServiceProcessEventOutcomeContext;
import com.orchestranetworks.userservice.UserServiceSetupDisplayContext;
import com.orchestranetworks.userservice.UserServiceSetupObjectContext;
import com.orchestranetworks.userservice.UserServiceValidateContext;
import com.orchestranetworks.userservice.declaration.ActivationContextOnDataset;
import com.orchestranetworks.userservice.declaration.UserServiceDeclaration;
import com.orchestranetworks.userservice.declaration.UserServicePropertiesDefinitionContext;
import com.orchestranetworks.userservice.declaration.WebComponentDeclarationContext;
import com.orchestranetworks.userservice.permission.UserServicePermission;

/**
 * "Documentation": the user guide of the accelerator (www/help/user-guide.html, French in user-guide-fr.html), shown in
 * the page, in the user's language. Opened from the perspective's Settings section and from the library's Actions menu.
 */
final class DocumentationService implements UserService<DatasetEntitySelection>
{
	static final String NAME = "Documentation";

	@Override
	public void setupObjectContext(final UserServiceSetupObjectContext<DatasetEntitySelection> pContext, final UserServiceObjectContextBuilder pBuilder)
	{
	}

	@Override
	public void setupDisplay(final UserServiceSetupDisplayContext<DatasetEntitySelection> pContext, final UserServiceDisplayConfigurator pConfigurator)
	{
		final boolean french = Locale.FRENCH.getLanguage().equals(pContext.getSession().getLocale().getLanguage());
		pConfigurator.setTitle(french ? "Guide de l'utilisateur" : "User guide");
		pConfigurator.setDetectionOfLostModificationDisabled(true);
		final String page = "/" + AIFunctionsPaths.MODULE_NAME + "/www/help/" + (french ? "user-guide-fr.html" : "user-guide.html") + "?v=" + AIFunctionsPaths.VERSION;
		pConfigurator.setContent((com.orchestranetworks.userservice.UserServicePane) (pPane, pWriter) -> pWriter
			.add("<iframe src='" + page + "' title='User guide' style='display:block;width:100%;height:calc(100vh - 120px);border:0;background:#fff'></iframe>"));
	}

	@Override
	public void validate(final UserServiceValidateContext<DatasetEntitySelection> pContext)
	{
	}

	@Override
	public UserServiceEventOutcome processEventOutcome(final UserServiceProcessEventOutcomeContext<DatasetEntitySelection> pContext,
		final UserServiceEventOutcome pOutcome)
	{
		return pOutcome;
	}

	/** Declared on the library dataset; available in perspectives. */
	static final class Declaration implements UserServiceDeclaration.OnDataset
	{
		private final ServiceKey key;

		Declaration(final String pModule)
		{
			this.key = ServiceKey.forModuleServiceName(pModule, DocumentationService.NAME);
		}

		@Override
		public ServiceKey getServiceKey()
		{
			return this.key;
		}

		@Override
		public UserService<DatasetEntitySelection> createUserService()
		{
			return new DocumentationService();
		}

		@Override
		public void defineActivation(final ActivationContextOnDataset pContext)
		{
			pContext.includeAllDatasets();
			pContext.setPermissionRule(pRule -> {
				final SchemaLocation s = pRule.getEntitySelection().getDataset().getSchemaLocation();
				return !s.isPublication() && AIFunctionsPaths.MODULE_NAME.equals(s.getModuleName())
					&& AIFunctionsPaths.LIBRARY_MODEL.equals(s.getPathInModule()) ? UserServicePermission.getEnabled() : UserServicePermission.getDisabled();
			});
		}

		@Override
		public void defineProperties(final UserServicePropertiesDefinitionContext pContext)
		{
			pContext.setLabel(UserMessage.createInfo("Documentation"));
			pContext.setDescription(UserMessage.createInfo("The user guide of the AI functions."));
			pContext.setGroup(AIFunctionsModuleRegistration.SERVICE_GROUP);
		}

		@Override
		public void declareWebComponent(final WebComponentDeclarationContext pContext)
		{
			pContext.setAvailableAsPerspectiveAction(true);
			pContext.setAvailableAsToolbarAction(false);
		}
	}
}
