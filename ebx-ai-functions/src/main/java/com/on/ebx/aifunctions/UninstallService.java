package com.on.ebx.aifunctions;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.onwbp.adaptation.Adaptation;
import com.onwbp.adaptation.AdaptationHome;
import com.onwbp.adaptation.AdaptationName;
import com.onwbp.adaptation.AdaptationTable;
import com.onwbp.adaptation.RequestResult;
import com.onwbp.base.text.UserMessage;
import com.orchestranetworks.instance.HomeKey;
import com.orchestranetworks.instance.Repository;
import com.orchestranetworks.schema.Path;
import com.orchestranetworks.schema.SchemaLocation;
import com.orchestranetworks.service.LoggingCategory;
import com.orchestranetworks.service.Procedure;
import com.orchestranetworks.service.ProcedureContext;
import com.orchestranetworks.service.ProcedureResult;
import com.orchestranetworks.service.ProgrammaticService;
import com.orchestranetworks.service.Role;
import com.orchestranetworks.service.ServiceKey;
import com.orchestranetworks.service.Session;
import com.orchestranetworks.ui.selection.DatasetEntitySelection;
import com.orchestranetworks.userservice.UserService;
import com.orchestranetworks.userservice.UserServiceAjaxContext;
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
 * "Remove from this server" (administrators only): the first of the two steps of an uninstallation, the second being to
 * delete {@code ebx-ai-functions.war}. It removes what the module set up by itself, and nothing else:
 * <ul>
 * <li>the AI Functions perspective;</li>
 * <li>the module's forms and explorer in the Layout Designer (rows of its two data models);</li>
 * <li>the dataspace permission rows it added for the perspective's profiles;</li>
 * <li>the AI Functions dataspace (library, tests, test runs, uses on tables, demo data): closed, then deleted.</li>
 * </ul>
 * Functions already installed on tables stay: they are standard AI Assistant functions of those data models and keep
 * working without the module. Backups under {@code <EBX home>/ai-functions} stay too.
 */
final class UninstallService implements UserService<DatasetEntitySelection>
{
	static final String NAME = "Uninstall";

	@Override
	public void setupObjectContext(final UserServiceSetupObjectContext<DatasetEntitySelection> pContext, final UserServiceObjectContextBuilder pBuilder)
	{
	}

	@Override
	public void setupDisplay(final UserServiceSetupDisplayContext<DatasetEntitySelection> pContext, final UserServiceDisplayConfigurator pConfigurator)
	{
		pConfigurator.setTitle("Remove AI Functions from this server");
		pConfigurator.setDetectionOfLostModificationDisabled(true);
		final Adaptation library = pContext.getEntitySelection().getDataset();
		final Repository repository = pContext.getRepository();
		final Session session = pContext.getSession();
		pConfigurator.setContent((com.orchestranetworks.userservice.UserServicePane) (pPane, pWriter) -> {
			final String url = pWriter.getURLForAjaxRequest((pAjax, pResponse) -> pResponse.getWriter().add(UninstallService.remove(pAjax)));
			pWriter.add(UninstallService.page(library, repository, session));
			pWriter.addJS(Html.JS);
			pWriter.addJS("window.aifRemoveAll=async function(b){if(!b.dataset.c){b.dataset.c='1';b.textContent='Click again to remove everything listed above';return;}"
				+ "b.disabled=true;b.textContent='Removing\u2026';var d=document.getElementById('aif_done');try{var o=JSON.parse(await aifAjax(" + Html.js(url)
				+ ",{op:'remove'}));var h='<div class=\"banner '+(o.ok?'ok':'ko')+'\"><div class=\"grow\"><b>'+(o.ok?'Removed.':'Not everything was removed.')+'</b><ul style=\"margin:6px 0 0 18px;padding:0\">';"
				+ "(o.steps||[]).forEach(function(s){var li=document.createElement('li');li.textContent=s;h+=li.outerHTML;});h+='</ul></div></div>';"
				+ "if(o.ok){h+='<div class=\"card\"><h3 style=\"margin-top:0\">Last step: delete the module file</h3><p>Delete <code>'+o.war+'</code>. "
				+ "Tomcat removes the module within a few seconds (in production mode, restart EBX). If EBX restarts before you delete it, the module sets itself up again: run this page again.</p></div>';"
				+ "document.getElementById('aif_main').style.display='none';}d.innerHTML=h;}catch(x){d.textContent='Stopped: '+x.message;b.disabled=false;}};");
		});
		pConfigurator.setRightButtons(pConfigurator.newCloseButton());
	}

	/** The page: what goes, what stays, the button. */
	private static String page(final Adaptation pLibrary, final Repository pRepository, final Session pSession)
	{
		final StringBuilder h = new StringBuilder(Html.STYLE).append("<div class='aif'>");
		if (!UninstallService.isAdministrator(pSession))
		{
			return h.append(Html.banner("ko", "<b>Only an EBX administrator can remove AI Functions from this server.</b>")).append("</div>").toString();
		}
		final List<String> installed = new ArrayList<>();
		int functions = 0;
		int uses = 0;
		if (pLibrary != null)
		{
			functions = UninstallService.count(pLibrary.getTable(AIFunctionsPaths.FUNCTION));
			final RequestResult r = pLibrary.getTable(AIFunctionsPaths.BINDING).createRequestResult(null);
			try
			{
				for (Adaptation b; (b = r.nextAdaptation()) != null;)
				{
					uses++;
					if ("INSTALLED".equals(b.getString(AIFunctionsPaths.field("status"))))
					{
						final Assignment a = Assignment.load(b, pRepository, pSession.getLocale());
						installed.add((a.function == null ? b.getString(AIFunctionsPaths.field("function")) : a.function.name) + " \u2014 "
							+ (a.tableLabel == null ? "a table" : a.tableLabel + " table") + (a.datasetLabel == null ? "" : " (" + a.datasetLabel + ")"));
					}
				}
			}
			finally
			{
				r.close();
			}
		}
		h.append("<div id='aif_main'>");
		h.append("<p class='lead'>Uninstalling AI Functions takes two steps: this page removes what the module set up in EBX, then you delete the file "
			+ "<code>ebx-ai-functions.war</code> from the server. Nothing else in EBX is changed.</p>");
		h.append("<div class='grid2'><div class='card'><h3 style='margin-top:0'>Removed by this page</h3><ul style='margin:0 0 0 18px;padding:0'>")
			.append("<li>The <b>AI Functions</b> dataspace: the library (").append(functions).append(" functions with their tests), the test runs, the ")
			.append(uses).append(" record(s) of <i>Used on tables</i>, and the demo data.</li>")
			.append("<li>The <b>AI Functions</b> perspective.</li>")
			.append("<li>The module's forms and explorer in the Layout Designer (if installed).</li>")
			.append("<li>The access rows the module added for the perspective's profiles.</li></ul></div>");
		h.append("<div class='card'><h3 style='margin-top:0'>Kept</h3><ul style='margin:0 0 0 18px;padding:0'>")
			.append("<li><b>Functions installed on your tables</b> stay in those tables' AI Assistant and keep working: they are standard EBX AI Assistant "
				+ "functions and do not need the module. In data models that are files of a module, the two comment lines the module wrote around each one are "
				+ "taken out (a copy of each file is kept).");
		if (installed.isEmpty())
		{
			h.append(" None is installed now.");
		}
		else
		{
			h.append(" Installed now:<ul style='margin:4px 0 0 18px;padding:0'>");
			for (final String i : installed)
			{
				h.append("<li>").append(Html.esc(i)).append("</li>");
			}
			h.append("</ul>To take one off a table first, open it in <i>Used on tables</i>, then <b>Review and install \u203a Remove from the table</b>.");
		}
		h.append("</li><li>The backups of the AI Assistant files the module changed, in <code>ai-functions</code> under the EBX home.</li>")
			.append("<li>Your data models, data and the other modules.</li></ul></div></div>");
		h.append("<div class='banner warn'><div class='grow'><b>This cannot be undone.</b> Test runs and the library's own changes are deleted. "
			+ "Installing the module again later sets up a new library, with the same functions.</div></div>");
		h.append("<button type='button' class='btn danger' onclick='aifRemoveAll(this)'>Remove AI Functions from this server</button>");
		h.append("</div><div id='aif_done' style='margin-top:12px'></div></div>");
		return h.toString();
	}

	/** The removal (AJAX, administrators only). Answers JSON: ok, steps, war. */
	private static String remove(final UserServiceAjaxContext pContext)
	{
		final ObjectNode out = AIFunctionsInstaller.MAPPER.createObjectNode();
		final ArrayNode steps = out.putArray("steps");
		final Session session = pContext.getSession();
		final Repository repository = pContext.getRepository();
		final LoggingCategory log = ModuleLog.get();
		boolean ok = true;
		if (!"remove".equals(pContext.getParameter("op")) || !UninstallService.isAdministrator(session))
		{
			out.put("ok", false);
			steps.add("Only an EBX administrator can remove AI Functions from this server.");
			return out.toString();
		}
		log.info("[ai-functions] removal from this server started by " + session.getUserReference().getUserId());
		ok &= UninstallService.detachModuleFiles(repository, session, steps);
		ok &= UninstallService.removePerspective(repository, session, steps);
		ok &= UninstallService.removeLayouts(repository, session, steps);
		ok &= UninstallService.removeDataspace(repository, session, steps);
		ok &= UninstallService.removeDataspaceRows(repository, session, steps);
		final String base = System.getProperty("catalina.base");
		out.put("war", base == null ? "webapps/ebx-ai-functions.war (in Tomcat's folder)"
			: new java.io.File(new java.io.File(base, "webapps"), AIFunctionsPaths.MODULE_NAME + ".war").getPath());
		out.put("ok", ok);
		for (final com.fasterxml.jackson.databind.JsonNode s : steps)
		{
			log.info("[ai-functions] removal: " + s.asText());
		}
		return out.toString();
	}

	/** Functions installed on module models stay; only the module's marker comments around them are taken out. */
	private static boolean detachModuleFiles(final Repository pRepository, final Session pSession, final ArrayNode pSteps)
	{
		final AdaptationHome home = pRepository.lookupHome(HomeKey.forBranchName(AIFunctionsPaths.DATASPACE));
		final Adaptation library = home == null ? null : home.findAdaptationOrNull(AdaptationName.forName(AIFunctionsPaths.LIBRARY_DATASET));
		if (library == null)
		{
			return true;
		}
		final java.util.Set<String> files = new java.util.TreeSet<>();
		boolean ok = true;
		final RequestResult r = library.getTable(AIFunctionsPaths.BINDING).createRequestResult(null);
		try
		{
			for (Adaptation b; (b = r.nextAdaptation()) != null;)
			{
				final Assignment a = Assignment.load(b, pRepository, Locale.ENGLISH);
				if (a.failure != null || a.isDma())
				{
					continue;
				}
				try
				{
					final java.io.File f = a.detach(pSession);
					if (f != null)
					{
						files.add(f.getName());
					}
				}
				catch (final Exception ex)
				{
					ok = false;
					pSteps.add("Markers around function " + (a.function == null ? "" : "“" + a.function.name + "” ") + "not taken out of "
						+ a.assistantFile.getName() + ": " + ex.getMessage());
				}
			}
		}
		finally
		{
			r.close();
		}
		if (!files.isEmpty())
		{
			pSteps.add("Functions installed on module data models kept; the module's markers around them were taken out of " + String.join(", ", files)
				+ " (copies kept in ai-functions/backups under the EBX home).");
		}
		return ok;
	}

	private static boolean removePerspective(final Repository pRepository, final Session pSession, final ArrayNode pSteps)
	{
		final AdaptationHome home = pRepository.lookupHome(HomeKey.forBranchName("ebx-manager"));
		final Adaptation perspective = home == null ? null : home.findAdaptationOrNull(AdaptationName.forName(PerspectiveInstaller.KEY));
		if (perspective == null)
		{
			pSteps.add("Perspective AI Functions: not found (already removed).");
			return true;
		}
		final ProcedureResult r = ProgrammaticService.createForSession(pSession, home).execute(new Procedure()
		{
			@Override
			public void execute(final ProcedureContext pContext) throws Exception
			{
				pContext.setAllPrivileges(true);
				pContext.doDelete(perspective.getAdaptationName(), true);
			}
		});
		pSteps.add(r.hasFailed() ? "Perspective AI Functions not removed: " + r.getExceptionFullMessage(Locale.ENGLISH) : "Perspective AI Functions removed.");
		return !r.hasFailed();
	}

	private static boolean removeLayouts(final Repository pRepository, final Session pSession, final ArrayNode pSteps)
	{
		final AdaptationHome home = pRepository.lookupHome(HomeKey.forBranchName(LayoutInstaller.DATASPACE));
		final Adaptation designer = home == null ? null : home.findAdaptationOrNull(AdaptationName.forName(LayoutInstaller.DATASET));
		if (designer == null)
		{
			pSteps.add("Layout Designer: not installed, nothing to remove.");
			return true;
		}
		final String[] models = { SchemaLocation.forPathInModule(AIFunctionsPaths.LIBRARY_MODEL, AIFunctionsPaths.MODULE_NAME).format(),
			SchemaLocation.forPathInModule(AIFunctionsPaths.DEMO_MODEL, AIFunctionsPaths.MODULE_NAME).format() };
		final int[] count = { 0 };
		final ProcedureResult r = ProgrammaticService.createForSession(pSession, home).execute(new Procedure()
		{
			@Override
			public void execute(final ProcedureContext pContext) throws Exception
			{
				pContext.setAllPrivileges(true);
				for (final Path t : new Path[] { LayoutInstaller.FORM_LAYOUT, LayoutInstaller.EXPLORER_LAYOUT })
				{
					if (designer.getSchemaNode().getNode(t) == null)
					{
						continue;
					}
					final AdaptationTable table = designer.getTable(t);
					for (final String model : models)
					{
						count[0] += UninstallService.delete(pContext, table, "./model='" + model.replace("'", "''") + "'");
					}
				}
			}
		});
		pSteps.add(r.hasFailed() ? "Layout Designer forms and explorer not removed: " + r.getExceptionFullMessage(Locale.ENGLISH)
			: "Layout Designer: " + count[0] + " form(s) and explorer(s) of the module removed.");
		return !r.hasFailed();
	}

	private static boolean removeDataspaceRows(final Repository pRepository, final Session pSession, final ArrayNode pSteps)
	{
		final AdaptationHome home = pRepository.lookupHome(HomeKey.forBranchName("ebx-dataSpaces"));
		final Adaptation dataset = home == null ? null : home.findAdaptationOrNull(AdaptationName.forName("ebx-dataSpaces"));
		final Path permissions = Path.parse("/repository/permissions");
		if (dataset == null || dataset.getSchemaNode().getNode(permissions) == null)
		{
			pSteps.add("Dataspace access rows: EBX's permissions table was not found, nothing removed.");
			return true;
		}
		final int[] count = { 0 };
		final ProcedureResult r = ProgrammaticService.createForSession(pSession, home).execute(new Procedure()
		{
			@Override
			public void execute(final ProcedureContext pContext) throws Exception
			{
				pContext.setAllPrivileges(true);
				// EBX deletes a dataspace's rows with it; this only catches rows left behind (never the owner's row, which EBX keeps)
				count[0] = UninstallService.delete(pContext, dataset.getTable(permissions), "./homeKey='B" + AIFunctionsPaths.DATASPACE.replace("'", "''")
					+ "' and ./profile!='Bowner'");
			}
		});
		if (r.hasFailed())
		{
			pSteps.add("Access rows of the AI Functions dataspace not removed (" + r.getExceptionFullMessage(Locale.ENGLISH)
				+ "): remove them in Administration \u203a Dataspaces \u203a Permissions.");
			return false;
		}
		if (count[0] > 0)
		{
			pSteps.add("Access rows left for the AI Functions dataspace removed (" + count[0] + ").");
		}
		return true;
	}

	/** Closes, then deletes the dataspace (both must run outside a procedure). */
	private static boolean removeDataspace(final Repository pRepository, final Session pSession, final ArrayNode pSteps)
	{
		final AdaptationHome home = pRepository.lookupHome(HomeKey.forBranchName(AIFunctionsPaths.DATASPACE));
		if (home == null)
		{
			pSteps.add("Dataspace AI Functions: not found (already removed).");
			return true;
		}
		try
		{
			if (home.isOpen())
			{
				pRepository.closeHome(home, pSession);
			}
		}
		catch (final Exception ex)
		{
			pSteps.add("Dataspace AI Functions not closed: " + ex.getMessage());
			return false;
		}
		try
		{
			pRepository.deleteHome(home, pSession);
			pSteps.add("Dataspace AI Functions deleted, with the library, the test runs, the uses on tables and the demo data.");
			return true;
		}
		catch (final Exception ex)
		{
			pSteps.add("Dataspace AI Functions closed but not deleted (" + ex.getMessage() + "): delete it in Administration \u203a Dataspaces.");
			return false;
		}
	}

	private static int delete(final ProcedureContext pContext, final AdaptationTable pTable, final String pXPath) throws Exception
	{
		final List<AdaptationName> names = new ArrayList<>();
		final RequestResult r = pTable.createRequestResult(pXPath);
		try
		{
			for (Adaptation a; (a = r.nextAdaptation()) != null;)
			{
				names.add(a.getAdaptationName());
			}
		}
		finally
		{
			r.close();
		}
		for (final AdaptationName n : names)
		{
			pContext.doDelete(n, false);
		}
		return names.size();
	}

	private static int count(final AdaptationTable pTable)
	{
		final RequestResult r = pTable.createRequestResult(null);
		try
		{
			return r.getSize();
		}
		finally
		{
			r.close();
		}
	}

	static boolean isAdministrator(final Session pSession)
	{
		return pSession != null && pSession.isUserInRole(Role.ADMINISTRATOR);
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

	/** Declared on the library dataset, for administrators; available in perspectives (Settings) and in the dataset's Actions menu. */
	static final class Declaration implements UserServiceDeclaration.OnDataset
	{
		private final ServiceKey key;

		Declaration(final String pModule)
		{
			this.key = ServiceKey.forModuleServiceName(pModule, UninstallService.NAME);
		}

		@Override
		public ServiceKey getServiceKey()
		{
			return this.key;
		}

		@Override
		public UserService<DatasetEntitySelection> createUserService()
		{
			return new UninstallService();
		}

		@Override
		public void defineActivation(final ActivationContextOnDataset pContext)
		{
			pContext.includeAllDatasets();
			pContext.setPermissionRule(pRule -> {
				final SchemaLocation s = pRule.getEntitySelection().getDataset().getSchemaLocation();
				return !s.isPublication() && AIFunctionsPaths.MODULE_NAME.equals(s.getModuleName()) && AIFunctionsPaths.LIBRARY_MODEL.equals(s.getPathInModule())
					&& UninstallService.isAdministrator(pRule.getSession()) ? UserServicePermission.getEnabled() : UserServicePermission.getDisabled();
			});
		}

		@Override
		public void defineProperties(final UserServicePropertiesDefinitionContext pContext)
		{
			pContext.setLabel(UserMessage.createInfo("Remove from this server"));
			pContext.setDescription(UserMessage.createInfo("Administrators: remove what AI Functions set up in EBX, before deleting the module's war."));
			pContext.setGroup(AIFunctionsModuleRegistration.SERVICE_GROUP);
		}

		@Override
		public void declareWebComponent(final WebComponentDeclarationContext pContext)
		{
			pContext.setAvailableAsPerspectiveAction(true);
			pContext.setAvailableAsToolbarAction(true);
		}
	}
}
