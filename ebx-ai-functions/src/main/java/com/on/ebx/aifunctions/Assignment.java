package com.on.ebx.aifunctions;

import java.io.File;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.onwbp.adaptation.Adaptation;
import com.onwbp.adaptation.AdaptationTable;
import com.onwbp.adaptation.RequestResult;
import com.orchestranetworks.instance.Repository;
import com.orchestranetworks.service.Procedure;
import com.orchestranetworks.service.ProcedureContext;
import com.orchestranetworks.service.ProcedureResult;
import com.orchestranetworks.service.ProgrammaticService;
import com.orchestranetworks.service.Session;
import com.orchestranetworks.service.ValueContextForUpdate;

/**
 * A function used on a table (a record of the "Used on tables" table, technically /root/Binding): everything the review
 * screen and the installation need, computed from the record. Installs into a module model by writing the model's
 * {@code _@assistant.xml} after a backup under the EBX home; data model assistant models are installed by the review
 * screen through EBX's own data-model tools, and the outcome is recorded here.
 */
final class Assignment
{
	Adaptation record;
	int id;
	FunctionDef function;
	TargetTable target;
	final Map<String, String> mapping = new LinkedHashMap<>();
	List<String> problems;
	String llm;
	BigDecimal temperature;
	String status;
	Integer installedId;
	String lastMessage;
	Date lastActionAt;
	String lastActionBy;
	Date activeSince;
	String dataspaceLabel;
	String datasetLabel;
	String tableLabel;
	/** Module models only. */
	File assistantFile;
	String existingText;
	AssistantXml.Merge merge;
	String failure;

	private Assignment()
	{
	}

	static Assignment load(final Adaptation pRecord, final Repository pRepository, final Locale pLocale)
	{
		final Assignment a = new Assignment();
		try
		{
			final Adaptation b = pRecord.getContainerTable().lookupAdaptationByPrimaryKey(pRecord.getOccurrencePrimaryKey());
			a.record = b;
			a.id = ((Integer) b.get(AIFunctionsPaths.field("id"))).intValue();
			a.status = b.getString(AIFunctionsPaths.field("status"));
			a.installedId = (Integer) b.get(AIFunctionsPaths.field("installedFunctionId"));
			a.lastMessage = b.getString(AIFunctionsPaths.field("lastMessage"));
			a.lastActionAt = (Date) b.get(AIFunctionsPaths.field("lastActionAt"));
			a.lastActionBy = b.getString(AIFunctionsPaths.field("lastActionBy"));
			a.activeSince = (Date) b.get(AIFunctionsPaths.field("activeSince"));
			final Adaptation library = b.getContainer();
			a.function = FunctionDef.of(FunctionDef.functionRecord(library, b.getString(AIFunctionsPaths.field("function"))));
			final String ds = b.getString(AIFunctionsPaths.field("targetDataspace"));
			final String dset = b.getString(AIFunctionsPaths.field("targetDataset"));
			a.target = TargetTable.resolve(pRepository, ds, dset, b.getString(AIFunctionsPaths.field("tablePath")), pLocale);
			a.dataspaceLabel = a.target.dataset.getHome().getLabelOrName(pLocale);
			a.datasetLabel = a.target.dataset.getLabelOrName(pLocale);
			a.tableLabel = TargetPicker.label(TargetPicker.tables(a.target.dataset, pLocale), a.target.tablePath);
			final String json = b.getString(AIFunctionsPaths.field("fieldMapping"));
			final JsonNode node = AIFunctionsInstaller.MAPPER.readTree(json == null || json.isEmpty() ? "{}" : json);
			final Iterator<Map.Entry<String, JsonNode>> it = node.fields();
			while (it.hasNext())
			{
				final Map.Entry<String, JsonNode> e = it.next();
				a.mapping.put(e.getKey(), e.getValue().asText(""));
			}
			a.problems = AssistantXml.problems(a.function, a.mapping, a.target);
			final String llm = b.getString(AIFunctionsPaths.field("llm"));
			a.llm = llm == null || llm.isEmpty() ? "1" : llm;
			a.temperature = (BigDecimal) b.get(AIFunctionsPaths.field("temperature"));
			if (!a.isDma())
			{
				a.assistantFile = a.target.assistantFile();
				if (a.assistantFile != null && a.assistantFile.isFile())
				{
					a.existingText = new String(Files.readAllBytes(a.assistantFile.toPath()), StandardCharsets.UTF_8);
				}
				if (a.problems.isEmpty())
				{
					// a function of the same name on the table without this use's markers (installed before the module was removed
					// and installed again, or by hand) is taken as this one and replaced, keeping its id: no duplicate
					a.merge = AssistantXml.mergeForPackage(a.existingText, a.id, a.installedId, a.function, a.mapping, a.target, a.llm, a.temperature);
				}
			}
		}
		catch (final Exception ex)
		{
			a.failure = ex.getMessage() == null ? ex.toString() : ex.getMessage();
		}
		return a;
	}

	/** Module models: whether this server may write the model's AI Assistant file (false for a packaged or read-only module, as on SaaS). */
	boolean moduleFilesWritable()
	{
		final File f = this.assistantFile;
		if (f == null || f.getParentFile() == null)
		{
			return false;
		}
		return f.exists() ? f.canWrite() : f.getParentFile().canWrite();
	}

	boolean isDma()
	{
		return this.target != null && this.target.schema.isPublication();
	}

	/** Installed: recorded as such, or (module models) the model's file already holds this function. */
	/** Module models: the model's file already holds exactly what would be written (nothing to update). */
	boolean upToDate()
	{
		return !this.isDma() && this.merge != null && this.existingText != null && this.merge.text.equals(this.existingText);
	}

	/** Whether the user's EBX permissions let them record a function on a table ("Used on tables" read-write in the library). */
	static boolean canUseOnTables(final Session pSession, final Adaptation pLibrary)
	{
		try
		{
			final com.orchestranetworks.schema.SchemaNode node = pLibrary.getSchemaNode().getNode(AIFunctionsPaths.BINDING);
			return pSession.getPermissions().getNodeAccessPermission(node, pLibrary).isReadWrite();
		}
		catch (final RuntimeException ex)
		{
			return true; // let EBX decide at save time
		}
	}

	/** Module models: the file holds the current version and EBX reloaded the model after it was written. */
	boolean isActive()
	{
		if (this.isDma())
		{
			return this.isInstalled();
		}
		return this.upToDate() && this.activeSince != null && (this.lastActionAt == null || !this.activeSince.before(this.lastActionAt));
	}

	/**
	 * Makes EBX reload the data models whose files changed (the "Refresh updated data models" tool), so that the AI
	 * Assistant uses the new file without a restart. Administrators only, development mode only.
	 */
	String refreshModels(final Session pSession, final Repository pRepository)
	{
		if (!Assignment.canWriteModuleFiles(pSession))
		{
			throw new IllegalStateException("Only an EBX administrator can refresh the data models.");
		}
		if (!AIFunctionsPaths.developmentMode())
		{
			throw new IllegalStateException("This EBX runs in production mode: the data models are reloaded at the next restart of EBX.");
		}
		final List<com.orchestranetworks.schema.SchemaLocation> reloaded = pRepository.refreshSchemas(false);
		final StringBuilder names = new StringBuilder();
		for (final com.orchestranetworks.schema.SchemaLocation l : reloaded)
		{
			final String f = l.format();
			names.append(names.length() == 0 ? "" : ", ").append(f.substring(f.lastIndexOf('/') + 1));
		}
		this.markActive(pSession);
		return "The data models were refreshed" + (names.length() == 0 ? "" : " (" + names + ")") + ".";
	}

	private void markActive(final Session pSession)
	{
		final Adaptation b = this.record;
		final Date now = new Date();
		ProgrammaticService.createForSession(pSession, b.getHome()).execute(new Procedure()
		{
			@Override
			public void execute(final ProcedureContext pProcedure) throws Exception
			{
				final ValueContextForUpdate v = pProcedure.getContext(b.getAdaptationName());
				v.setValue(now, AIFunctionsPaths.field("activeSince"));
				pProcedure.doModifyContent(b, v);
			}
		});
		this.activeSince = now;
	}

	/** Writing a module model's file is limited to EBX administrators (data model assistant models: EBX checks the rights). */
	static boolean canWriteModuleFiles(final Session pSession)
	{
		return pSession.isUserInRole(com.orchestranetworks.service.Role.ADMINISTRATOR);
	}

	boolean isInstalled()
	{
		// module models: this use's own block is in the file (a function only matched by name is not installed by this use yet)
		return "INSTALLED".equals(this.status) || !this.isDma() && this.merge != null && this.merge.replaced && !this.merge.adopted;
	}

	/** The definition, as it will be written: XML for every kind of model (shown under "View XML"). */
	String xml()
	{
		final int fid = this.merge != null ? this.merge.functionId : this.installedId != null ? this.installedId.intValue() : 0;
		return AssistantXml.element(fid, this.function, this.mapping, this.target, this.llm, this.temperature);
	}

	/** The arguments of set_ai_assistant_function for a data model assistant model. */
	ObjectNode mcpArguments()
	{
		return AssistantXml.mcpArguments(this.function, this.mapping, this.target, this.llm, this.temperature);
	}

	/** The publication name of a data model assistant model. */
	String publication()
	{
		return this.target.schema.getPublicationName();
	}

	/** The URL of the target table in the EBX user interface. */
	String tableUrl()
	{
		return "/ebx-ui/ui/advanced/data/B" + this.target.dataset.getHome().getKey().getName() + "/" + this.target.dataset.getAdaptationName().getStringName()
			+ this.target.tablePath;
	}

	// ------------------------------------------------------------------ module models

	/** Writes the function into the model's _@assistant.xml (backup first). Returns the message shown to the user. */
	String installModule(final Session pSession, final Repository pRepository) throws Exception
	{
		if (!Assignment.canWriteModuleFiles(pSession))
		{
			throw new IllegalStateException("Only an EBX administrator can change the file of this data model. Ask an administrator to open this page and install it.");
		}
		if (this.merge == null || this.assistantFile == null)
		{
			throw new IllegalStateException(this.assistantFile == null
				? "The file of this data model cannot be written from here (the model is packaged in an archive)."
				: "Finish the field mapping first.");
		}
		final String verb = this.isInstalled() ? "Updated in" : "Added to";
		final File backup = Assignment.backup(this.assistantFile, this.existingText);
		Files.write(this.assistantFile.toPath(), this.merge.text.getBytes(StandardCharsets.UTF_8));
		this.markModelUpdated();
		Assignment.log(pSession, "install", this.function.code + " as function " + this.merge.functionId, this.assistantFile, backup);
		this.update(pSession, "INSTALLED", Integer.valueOf(this.merge.functionId), verb + " the AI Assistant of " + this.tableLabel + " as function "
			+ this.merge.functionId + ". A copy of the previous file is in " + (backup == null ? "(no previous file)" : backup.getPath()) + ".");
		this.existingText = this.merge.text;
		return this.activateIfPossible(pSession, pRepository, verb + " the AI Assistant of " + this.tableLabel + ".");
	}

	String removeModule(final Session pSession, final Repository pRepository) throws Exception
	{
		if (!Assignment.canWriteModuleFiles(pSession))
		{
			throw new IllegalStateException("Only an EBX administrator can change the file of this data model. Ask an administrator to open this page.");
		}
		final String text = AssistantXml.remove(this.existingText, this.id);
		if (text == null)
		{
			this.update(pSession, "REMOVED", null, "The function was not found in the model's file: nothing to remove.");
			return "Nothing to remove: the function is not in the model.";
		}
		final File backup = Assignment.backup(this.assistantFile, this.existingText);
		Files.write(this.assistantFile.toPath(), text.getBytes(StandardCharsets.UTF_8));
		this.markModelUpdated();
		Assignment.log(pSession, "remove", this.function.code, this.assistantFile, backup);
		this.update(pSession, "REMOVED", null, "Removed from the AI Assistant of " + this.tableLabel + ". Backup: " + backup.getPath() + ".");
		return this.activateIfPossible(pSession, pRepository, "Removed from the AI Assistant of " + this.tableLabel + ".");
	}

	/**
	 * Module models, when the module is removed from the server: takes this use's two marker comments out of the model's
	 * AI Assistant file and keeps the function between them as it is, so that it stays a plain AI Assistant function and a
	 * later installation of the module (whose "Used on tables" ids start again) cannot mistake it for one of its own.
	 * A copy of the previous file is kept. Returns the file changed, or null when there was nothing to change.
	 */
	File detach(final Session pSession) throws Exception
	{
		if (this.isDma() || this.existingText == null || this.assistantFile == null || !this.moduleFilesWritable())
		{
			return null;
		}
		String text = this.existingText;
		for (final String marker : new String[] { AssistantXml.begin(this.id), AssistantXml.end(this.id) })
		{
			final int at = text.indexOf(marker);
			if (at < 0)
			{
				return null;
			}
			final int start = text.lastIndexOf('\n', at) + 1;
			int stop = at + marker.length();
			if (stop < text.length() && text.charAt(stop) == '\n' && text.substring(start, at).trim().isEmpty())
			{
				stop++;
			}
			text = text.substring(0, text.substring(start, at).trim().isEmpty() ? start : at) + text.substring(stop);
		}
		final File backup = Assignment.backup(this.assistantFile, this.existingText);
		Files.write(this.assistantFile.toPath(), text.getBytes(StandardCharsets.UTF_8));
		Assignment.log(pSession, "detach", this.function == null ? "binding " + this.id : this.function.code, this.assistantFile, backup);
		return this.assistantFile;
	}

	/** In development mode, reloads the data models at once; otherwise the change waits for the next restart. */
	private String activateIfPossible(final Session pSession, final Repository pRepository, final String pDone)
	{
		if (!AIFunctionsPaths.developmentMode())
		{
			return pDone + " EBX runs in production mode: the change takes effect at the next restart of EBX.";
		}
		try
		{
			this.refreshModels(pSession, pRepository);
			return pDone + " The data model was reloaded: the change is active now.";
		}
		catch (final RuntimeException ex)
		{
			return pDone + " The data model could not be reloaded (" + ex.getMessage() + "); use Activate now, or restart EBX.";
		}
	}

	/**
	 * Marks the model's XSD as updated (its date only, the content is untouched), so that "Refresh updated data models"
	 * reloads it together with its AI Assistant file.
	 */
	private void markModelUpdated()
	{
		try
		{
			final File xsd = this.target.schema.getFileOrNull();
			if (xsd != null && xsd.isFile())
			{
				xsd.setLastModified(System.currentTimeMillis());
			}
		}
		catch (final RuntimeException ex)
		{
			// the refresh tool may then need "Refresh all data models"
		}
	}

	/**
	 * Copies a file before it is changed, under {@code <EBX home>/ai-functions/backups/<module folder>/}: once as
	 * {@code <name>.original} (the state before this module ever touched it), and each time with a timestamp.
	 */
	static File backup(final File pFile, final String pText) throws Exception
	{
		final File folder = new File(new File(AIFunctionsPaths.homeFolder(), "backups"), Assignment.moduleFolder(pFile));
		Files.createDirectories(folder.toPath());
		if (pText == null)
		{
			// the file did not exist: remember it, so that a roll back deletes the file instead of restoring our first version
			final File absent = new File(folder, pFile.getName() + ".original-absent");
			if (!absent.exists() && !new File(folder, pFile.getName() + ".original").exists())
			{
				Files.write(absent.toPath(), ("The model had no " + pFile.getName() + " before ebx-ai-functions created it. To roll back, delete "
					+ pFile.getPath() + System.lineSeparator()).getBytes(StandardCharsets.UTF_8));
			}
			return null;
		}
		final File original = new File(folder, pFile.getName() + ".original");
		if (!original.exists() && !new File(folder, pFile.getName() + ".original-absent").exists())
		{
			Files.write(original.toPath(), pText.getBytes(StandardCharsets.UTF_8));
		}
		final File copy = new File(folder, pFile.getName() + "." + new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date()));
		Files.write(copy.toPath(), pText.getBytes(StandardCharsets.UTF_8));
		return copy;
	}

	/** The module folder of a model file (the folder holding src/main/webapp, or the webapp folder). */
	static String moduleFolder(final File pFile)
	{
		for (File f = pFile; f != null; f = f.getParentFile())
		{
			if ("WEB-INF".equals(f.getName()) && f.getParentFile() != null)
			{
				final File webapp = f.getParentFile();
				final File main = webapp.getParentFile();
				final File src = main == null ? null : main.getParentFile();
				if ("webapp".equals(webapp.getName()) && main != null && "main".equals(main.getName()) && src != null && "src".equals(src.getName())
					&& src.getParentFile() != null)
				{
					return src.getParentFile().getName();
				}
				return webapp.getName();
			}
		}
		return "other";
	}

	static void log(final Session pSession, final String pAction, final String pWhat, final File pFile, final File pBackup)
	{
		try
		{
			final File log = new File(AIFunctionsPaths.homeFolder(), "changes.log");
			Files.createDirectories(log.getParentFile().toPath());
			final String line = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date()) + "\t" + pSession.getUserReference().getUserId() + "\t" + pAction
				+ "\t" + pWhat + "\t" + pFile + "\tbackup=" + (pBackup == null ? "-" : pBackup.getPath()) + System.lineSeparator();
			Files.write(log.toPath(), line.getBytes(StandardCharsets.UTF_8), StandardOpenOption.CREATE, StandardOpenOption.APPEND);
		}
		catch (final Exception ex)
		{
			// the change itself succeeded; the log is a convenience
		}
	}

	// ------------------------------------------------------------------ record

	void update(final Session pSession, final String pStatus, final Integer pFunctionId, final String pMessage)
	{
		final Adaptation b = this.record;
		final ProcedureResult result = ProgrammaticService.createForSession(pSession, b.getHome()).execute(new Procedure()
		{
			@Override
			public void execute(final ProcedureContext pProcedure) throws Exception
			{
				final ValueContextForUpdate v = pProcedure.getContext(b.getAdaptationName());
				v.setValue(pStatus, AIFunctionsPaths.field("status"));
				if (pFunctionId != null || "REMOVED".equals(pStatus))
				{
					v.setValue(pFunctionId, AIFunctionsPaths.field("installedFunctionId"));
				}
				v.setValue(pMessage, AIFunctionsPaths.field("lastMessage"));
				v.setValue(new Date(), AIFunctionsPaths.field("lastActionAt"));
				v.setValue(pSession.getUserReference().getUserId(), AIFunctionsPaths.field("lastActionBy"));
				pProcedure.doModifyContent(b, v);
			}
		});
		if (result.hasFailed())
		{
			throw new IllegalStateException(result.getExceptionFullMessage(Locale.ENGLISH));
		}
		this.status = pStatus;
		this.installedId = pFunctionId;
		this.lastMessage = pMessage;		Stats.refresh(b.getContainer(), pSession, null);
	}

	/**
	 * Creates the record of a function used on a table, or updates the existing one for the same function and table.
	 * Returns its id.
	 */
	static int save(final Session pSession, final Adaptation pLibrary, final FunctionDef pFunction, final String pDataspace, final String pDataset,
		final TargetTable pTarget, final Map<String, String> pMapping, final String pLlm, final String pTableLabel)
	{
		final ObjectNode json = AIFunctionsInstaller.MAPPER.createObjectNode();
		pMapping.forEach(json::put);
		final List<String> problems = AssistantXml.problems(pFunction, pMapping, pTarget);
		final int[] id = { 0 };
		final ProcedureResult result = ProgrammaticService.createForSession(pSession, pLibrary.getHome()).execute(new Procedure()
		{
			@Override
			public void execute(final ProcedureContext pProcedure) throws Exception
			{
				final AdaptationTable bindings = pLibrary.getTable(AIFunctionsPaths.BINDING);
				Adaptation existing = null;
				final RequestResult r = bindings.createRequestResult("./function='" + pFunction.code.replace("'", "''") + "' and ./targetDataspace='"
					+ pDataspace.replace("'", "''") + "' and ./targetDataset='" + pDataset.replace("'", "''") + "' and ./tablePath='"
					+ pTarget.tablePath.replace("'", "''") + "'");
				try
				{
					existing = r.nextAdaptation();
				}
				finally
				{
					r.close();
				}
				final ValueContextForUpdate v = existing == null ? pProcedure.getContextForNewOccurrence(bindings) : pProcedure.getContext(existing.getAdaptationName());
				v.setValue(pFunction.code, AIFunctionsPaths.field("function"));
				v.setValue(pDataspace, AIFunctionsPaths.field("targetDataspace"));
				v.setValue(pDataset, AIFunctionsPaths.field("targetDataset"));
				v.setValue(pTarget.tablePath, AIFunctionsPaths.field("tablePath"));
				v.setValue(pTableLabel, AIFunctionsPaths.field("tableLabel"));
				v.setValue(pTarget.modelKind(), AIFunctionsPaths.field("modelKind"));
				v.setValue(pTarget.schema.format(), AIFunctionsPaths.field("dataModel"));
				v.setValue(AIFunctionsInstaller.MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(json), AIFunctionsPaths.field("fieldMapping"));
				v.setValue(pLlm == null || pLlm.isEmpty() ? null : pLlm, AIFunctionsPaths.field("llm"));
				v.setValue(Boolean.TRUE, AIFunctionsPaths.field("enabled"));
				if (existing == null)
				{
					v.setValue("DRAFT", AIFunctionsPaths.field("status"));
				}
				v.setValue(problems.isEmpty() ? "Fields chosen; ready to install." : String.join("\n", problems), AIFunctionsPaths.field("lastMessage"));
				v.setValue(new Date(), AIFunctionsPaths.field("lastActionAt"));
				v.setValue(pSession.getUserReference().getUserId(), AIFunctionsPaths.field("lastActionBy"));
				final Adaptation saved = existing == null ? pProcedure.doCreateOccurrence(v, bindings) : pProcedure.doModifyContent(existing, v);
				id[0] = ((Integer) saved.get(AIFunctionsPaths.field("id"))).intValue();
			}
		});
		if (result.hasFailed())
		{
			throw new IllegalStateException(result.getExceptionFullMessage(Locale.ENGLISH));
		}
		Stats.refresh(pLibrary, pSession, null);
		return id[0];
	}

	static Adaptation byId(final Adaptation pLibrary, final int pId)
	{
		final AdaptationTable t = pLibrary.getTable(AIFunctionsPaths.BINDING);
		return t.lookupAdaptationByPrimaryKey(t.computePrimaryKey(new Object[] { Integer.valueOf(pId) }));
	}
}
