package com.on.ebx.aifunctions;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.onwbp.adaptation.Adaptation;
import com.onwbp.adaptation.AdaptationHome;
import com.onwbp.adaptation.AdaptationName;
import com.onwbp.adaptation.AdaptationReference;
import com.onwbp.adaptation.AdaptationTable;
import com.onwbp.adaptation.RequestResult;
import com.onwbp.base.text.UserMessage;
import com.orchestranetworks.instance.HomeCreationSpec;
import com.orchestranetworks.instance.HomeKey;
import com.orchestranetworks.instance.Repository;
import com.orchestranetworks.schema.Path;
import com.orchestranetworks.schema.SchemaLocation;
import com.orchestranetworks.service.LoggingCategory;
import com.orchestranetworks.service.OperationException;
import com.orchestranetworks.service.Procedure;
import com.orchestranetworks.service.ProcedureContext;
import com.orchestranetworks.service.ProcedureResult;
import com.orchestranetworks.service.Profile;
import com.orchestranetworks.service.ProgrammaticService;
import com.orchestranetworks.service.Session;
import com.orchestranetworks.service.ValueContextForUpdate;

/**
 * Creates the AIFunctions dataspace, its two datasets, and seeds them from the packaged function pack.
 * <p>
 * Idempotent and conservative: an existing row is never modified (a user may have edited a prompt or a test case),
 * only missing pack rows are added; demo rows are added only to an empty demo table. A dataset of the same name that
 * is not built on this module's models stops the installation without writing anything.
 */
public final class AIFunctionsInstaller
{
	static final ObjectMapper MAPPER = new ObjectMapper();

	private AIFunctionsInstaller()
	{
	}

	public static synchronized void install(final Repository pRepository, final Session pSession, final String pModuleName, final LoggingCategory pLog)
	{
		try
		{
			AIFunctionsInstaller.reloadOwnModelsIfNeeded(pRepository, pLog);
			final AdaptationHome home = AIFunctionsInstaller.ensureDataspace(pRepository, pSession, pLog);
			final Adaptation library = AIFunctionsInstaller.ensureDataset(home, pSession, pModuleName, AIFunctionsPaths.LIBRARY_DATASET,
				AIFunctionsPaths.LIBRARY_MODEL, AIFunctionsPaths.LIBRARY_LABEL, pLog);
			final Adaptation demo = AIFunctionsInstaller.ensureDataset(home, pSession, pModuleName, AIFunctionsPaths.DEMO_DATASET,
				AIFunctionsPaths.DEMO_MODEL, AIFunctionsPaths.DEMO_LABEL, pLog);
			final JsonNode pack = AIFunctionsInstaller.readPack();
			if (pack == null)
			{
				pLog.error("[ai-functions] " + AIFunctionsPaths.PACK_RESOURCE + " is missing from the module's classes: nothing seeded");
				return;
			}
			if (library != null)
			{
				AIFunctionsInstaller.seedLibrary(home, pSession, library, pack, pLog);
				AIFunctionsInstaller.replaceRetiredTestModel(home, pSession, library, pLog);
			}
			if (demo != null)
			{
				AIFunctionsInstaller.seedDemo(home, pSession, demo, pack, pLog);
			}
			AIFunctionsInstaller.relabel(home, pSession, library, demo, pLog);
			Stats.refresh(library, pSession, pLog);
			LayoutInstaller.install(pRepository, pSession, pModuleName, pLog);
			final Integer explorer = LayoutInstaller.installExplorer(pRepository, pSession, pModuleName, pLog);
			PerspectiveInstaller.install(pRepository, pSession, explorer, pLog);
			DataspaceAccess.grant(pRepository, pSession, pLog);
		}
		catch (final Exception ex)
		{
			pLog.error("[ai-functions] installation failed", ex);
		}
	}

	/**
	 * After a new version of this module is deployed without restarting EBX, its data models may still be the previous
	 * ones. In development mode, EBX can reload the data models whose files changed ("Refresh updated data models"):
	 * done here at each start. In production mode the new model is read at the next restart; a warning is logged when
	 * the library's model lacks a field this version needs.
	 */
	private static void reloadOwnModelsIfNeeded(final Repository pRepository, final LoggingCategory pLog)
	{
		final AdaptationHome home = pRepository.lookupHome(HomeKey.forBranchName(AIFunctionsPaths.DATASPACE));
		final Adaptation library = home == null ? null : home.findAdaptationOrNull(AdaptationName.forName(AIFunctionsPaths.LIBRARY_DATASET));
		if (library == null)
		{
			return;
		}
		if (AIFunctionsPaths.developmentMode())
		{
			// reloads only the data models whose files changed: nothing when the module's models are unchanged
			try
			{
				final java.util.List<?> reloaded = pRepository.refreshSchemas(false);
				if (!reloaded.isEmpty())
				{
					pLog.info("[ai-functions] data models reloaded: " + reloaded.size());
				}
			}
			catch (final RuntimeException ex)
			{
				pLog.warn("[ai-functions] data models not reloaded: " + ex);
			}
			return;
		}
		if (library.getSchemaNode().getNode(Path.parse("/root/Slot/need")) == null)
		{
			pLog.warn("[ai-functions] the library's data model is older than this module: restart EBX to load the new one");
		}
	}

	// ------------------------------------------------------------------ dataspace and datasets

	private static AdaptationHome ensureDataspace(final Repository pRepository, final Session pSession, final LoggingCategory pLog)
		throws OperationException
	{
		final HomeKey key = HomeKey.forBranchName(AIFunctionsPaths.DATASPACE);
		AdaptationHome home = pRepository.lookupHome(key);
		if (home == null)
		{
			final HomeCreationSpec spec = new HomeCreationSpec();
			spec.setKey(key);
			spec.setParent(pRepository.getReferenceBranch());
			spec.setOwner(Profile.ADMINISTRATOR);
			spec.setLabel(UserMessage.createInfo(AIFunctionsPaths.DATASPACE_LABEL));
			spec.setDescription(UserMessage.createInfo("ebx-ai-functions: library of AI Assistant functions, test cases, evaluation runs, and a demo dataset."));
			home = pRepository.createHome(spec, pSession);
			pLog.info("[ai-functions] dataspace " + AIFunctionsPaths.DATASPACE + " created");
		}
		return home;
	}

	private static Adaptation ensureDataset(final AdaptationHome pHome, final Session pSession, final String pModuleName, final String pName,
		final String pModel, final String pLabel, final LoggingCategory pLog)
	{
		final SchemaLocation location = SchemaLocation.forPathInModule(pModel, pModuleName);
		final Adaptation existing = pHome.findAdaptationOrNull(AdaptationName.forName(pName));
		if (existing != null)
		{
			if (!location.equals(existing.getSchemaLocation()))
			{
				pLog.error("[ai-functions] dataset " + AIFunctionsPaths.DATASPACE + "/" + pName + " uses " + existing.getSchemaLocation().format()
					+ ", not " + location.format() + ": left untouched. Use -Debx.aifunctions.dataspace=<key> to install elsewhere.");
				return null;
			}
			return existing;
		}
		final ProcedureResult result = ProgrammaticService.createForSession(pSession, pHome).execute(new Procedure()
		{
			@Override
			public void execute(final ProcedureContext pContext) throws Exception
			{
				pContext.setAllPrivileges(true);
				final Adaptation created = pContext.doCreateRoot(location, AdaptationReference.forPersistentName(pName), Profile.ADMINISTRATOR);
				pContext.setInstanceLabel(created, UserMessage.createInfo(pLabel));
			}
		});
		if (result.hasFailed())
		{
			pLog.error("[ai-functions] dataset " + pName + " creation failed: " + result.getExceptionFullMessage(Locale.ENGLISH));
			return null;
		}
		pLog.info("[ai-functions] dataset " + pName + " created");
		return pHome.findAdaptationOrNull(AdaptationName.forName(pName));
	}

	/** Aligns the labels of the dataspace and datasets created by an earlier version (AI Functions, AI Function Library, AI Function Demo). */
	private static void relabel(final AdaptationHome pHome, final Session pSession, final Adaptation pLibrary, final Adaptation pDemo, final LoggingCategory pLog)
	{
		// always written for each locale: a label lookup falls back across locales, so a stale locale cannot be detected reliably
		final boolean home = true;
		final boolean lib = pLibrary != null && !AIFunctionsPaths.LIBRARY_LABEL.equals(pLibrary.getLabel(Locale.US));
		final boolean demo = pDemo != null && !AIFunctionsPaths.DEMO_LABEL.equals(pDemo.getLabel(Locale.US));
		if (home)
		{
			try
			{
				// every locale of the repository's documentation (en-US, fr-FR, it-IT on a FastTrack)
				for (final Locale locale : new Locale[] { Locale.US, Locale.FRANCE, Locale.ITALY })
				{
					pHome.getRepository().setDocumentationLabel(pHome, AIFunctionsPaths.DATASPACE_LABEL, locale, pSession);
				}
			}
			catch (final Exception ex)
			{
				pLog.error("[ai-functions] dataspace label not updated: " + ex.getMessage());
			}
		}
		if (!lib && !demo)
		{
			return;
		}
		final ProcedureResult result = ProgrammaticService.createForSession(pSession, pHome).execute(new Procedure()
		{
			@Override
			public void execute(final ProcedureContext pContext) throws Exception
			{
				pContext.setAllPrivileges(true);
				if (lib)
				{
					pContext.setInstanceLabel(pLibrary, UserMessage.createInfo(AIFunctionsPaths.LIBRARY_LABEL));
				}
				if (demo)
				{
					pContext.setInstanceLabel(pDemo, UserMessage.createInfo(AIFunctionsPaths.DEMO_LABEL));
				}
			}
		});
		if (result.hasFailed())
		{
			pLog.error("[ai-functions] labels not updated: " + result.getExceptionFullMessage(Locale.ENGLISH));
		}
		else
		{
			pLog.info("[ai-functions] labels updated (AI Functions, AI Function Library, AI Function Demo)");
		}
	}

	/** A default test model that the provider has retired (gpt-5-mini...) is replaced in Settings by its successor. */
	private static void replaceRetiredTestModel(final AdaptationHome pHome, final Session pSession, final Adaptation pLibrary, final LoggingCategory pLog)
	{
		final com.orchestranetworks.schema.Path path = com.orchestranetworks.schema.Path.parse("/root/Settings/evaluationModel");
		final String model;
		try
		{
			model = pLibrary.getString(path);
		}
		catch (final RuntimeException ex)
		{
			return;
		}
		if (!Labels.retired(model))
		{
			return;
		}
		final String next = Labels.current(model);
		final ProcedureResult result = ProgrammaticService.createForSession(pSession, pHome).execute(new Procedure()
		{
			@Override
			public void execute(final ProcedureContext pContext) throws Exception
			{
				pContext.setAllPrivileges(true);
				final com.orchestranetworks.service.ValueContextForUpdate vc = pContext.getContext(pLibrary.getAdaptationName());
				vc.setValue(next, path);
				pContext.doModifyContent(pLibrary, vc);
			}
		});
		if (result.hasFailed())
		{
			pLog.error("[ai-functions] default test model " + model + " not replaced: " + result.getExceptionFullMessage(Locale.ENGLISH));
		}
		else
		{
			pLog.info("[ai-functions] default test model " + model + " (retired) replaced by " + next + " in Settings");
		}
	}

	// ------------------------------------------------------------------ pack

	static JsonNode readPack() throws IOException
	{
		try (InputStream in = AIFunctionsInstaller.class.getResourceAsStream(AIFunctionsPaths.PACK_RESOURCE))
		{
			return in == null ? null : AIFunctionsInstaller.MAPPER.readTree(in);
		}
	}

	/** A row to add: its table, primary key values and field values (all as XML Schema strings). */
	private static final class Row
	{
		final Path table;
		final Object[] key;
		final List<String[]> values = new ArrayList<>();

		Row(final Path pTable, final Object... pKey)
		{
			this.table = pTable;
			this.key = pKey;
		}

		Row set(final String pField, final String pValue)
		{
			if (pValue != null)
			{
				this.values.add(new String[] { pField, pValue });
			}
			return this;
		}
	}

	/**
	 * Seeds the library from the pack. A function not in the library is added with its slots and test cases. A function
	 * whose stored version differs from the pack's is upgraded, unless "Keep local changes" (locked) is set: its fields are
	 * rewritten, its slots replaced, and its pack test cases (ids starting with {@code <code>-}) replaced; test cases added
	 * by users under other ids are kept. Functions the pack lists as retired are deleted with their slots, tests and runs when no table uses them; otherwise they get the status RETIRED (kept because
	 * bindings and evaluation runs may refer to them).
	 */
	private static void seedLibrary(final AdaptationHome pHome, final Session pSession, final Adaptation pLibrary, final JsonNode pPack,
		final LoggingCategory pLog)
	{
		final String packName = AIFunctionsInstaller.text(pPack, "pack");
		final String version = AIFunctionsInstaller.text(pPack, "version");
		final int[] counts = new int[4]; // added, upgraded, retired, kept
		final ProcedureResult result = ProgrammaticService.createForSession(pSession, pHome).execute(new Procedure()
		{
			@Override
			public void execute(final ProcedureContext pContext) throws Exception
			{
				pContext.setAllPrivileges(true);
				final AdaptationTable functions = pLibrary.getTable(AIFunctionsPaths.FUNCTION);
				for (final JsonNode fn : pPack.path("functions"))
				{
					final String code = AIFunctionsInstaller.text(fn, "code");
					final Row function = AIFunctionsInstaller.functionRow(fn, packName, version);
					final List<Row> children = AIFunctionsInstaller.childRows(fn);
					final Adaptation existing = functions.lookupAdaptationByPrimaryKey(functions.computePrimaryKey(function.key));
					if (existing == null)
					{
						AIFunctionsInstaller.create(pContext, pLibrary, function);
						for (final Row child : children)
						{
							AIFunctionsInstaller.createIfMissing(pContext, pLibrary, child);
						}
						counts[0]++;
					}
					else if (!AIFunctionsInstaller.isLocked(existing) && !version.equals(existing.getString(AIFunctionsPaths.field("version"))))
					{
						AIFunctionsInstaller.modify(pContext, existing, function);
						AIFunctionsInstaller.deleteWhere(pContext, pLibrary.getTable(AIFunctionsPaths.SLOT), "./function='" + code + "'", null);
						AIFunctionsInstaller.deleteWhere(pContext, pLibrary.getTable(AIFunctionsPaths.TEST_CASE), "./function='" + code + "'", code + "-");
						for (final Row child : children)
						{
							AIFunctionsInstaller.createIfMissing(pContext, pLibrary, child);
						}
						counts[1]++;
					}
					else
					{
						for (final Row child : children)
						{
							AIFunctionsInstaller.createIfMissing(pContext, pLibrary, child);
						}
						counts[3]++;
					}
				}
				// a function replaced by another one: the tables it is used on move to the new one (same inputs and outputs)
				final java.util.Iterator<java.util.Map.Entry<String, JsonNode>> renamed = pPack.path("renamed").fields();
				while (renamed.hasNext())
				{
					final java.util.Map.Entry<String, JsonNode> r = renamed.next();
					final com.onwbp.adaptation.RequestResult uses = pLibrary.getTable(AIFunctionsPaths.BINDING)
						.createRequestResult("./function='" + r.getKey().replace("'", "''") + "'");
					try
					{
						for (Adaptation b; (b = uses.nextAdaptation()) != null;)
						{
							final com.orchestranetworks.service.ValueContextForUpdate v = pContext.getContext(b.getAdaptationName());
							v.setValue(r.getValue().asText(), AIFunctionsPaths.field("function"));
							pContext.doModifyContent(b, v);
						}
					}
					finally
					{
						uses.close();
					}
				}
				// inputs and outputs renamed by a newer pack: the tables the function is used on keep their field choices
				final java.util.Iterator<java.util.Map.Entry<String, JsonNode>> moved = pPack.path("slotRenamed").fields();
				while (moved.hasNext())
				{
					final java.util.Map.Entry<String, JsonNode> m = moved.next();
					final com.onwbp.adaptation.RequestResult uses = pLibrary.getTable(AIFunctionsPaths.BINDING)
						.createRequestResult("./function='" + m.getKey().replace("'", "''") + "'");
					try
					{
						for (Adaptation b; (b = uses.nextAdaptation()) != null;)
						{
							final String json = b.getString(AIFunctionsPaths.field("fieldMapping"));
							final com.fasterxml.jackson.databind.node.ObjectNode mapping = json == null || json.isEmpty() ? AIFunctionsInstaller.MAPPER.createObjectNode()
								: (com.fasterxml.jackson.databind.node.ObjectNode) AIFunctionsInstaller.MAPPER.readTree(json);
							boolean changed = false;
							final java.util.Iterator<java.util.Map.Entry<String, JsonNode>> renames = m.getValue().fields();
							while (renames.hasNext())
							{
								final java.util.Map.Entry<String, JsonNode> r = renames.next();
								if (mapping.has(r.getKey()) && !mapping.has(r.getValue().asText()))
								{
									mapping.set(r.getValue().asText(), mapping.get(r.getKey()));
									mapping.remove(r.getKey());
									changed = true;
								}
							}
							if (changed)
							{
								final com.orchestranetworks.service.ValueContextForUpdate v = pContext.getContext(b.getAdaptationName());
								v.setValue(AIFunctionsInstaller.MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(mapping), AIFunctionsPaths.field("fieldMapping"));
								pContext.doModifyContent(b, v);
								pLog.info("[ai-functions] used on tables " + b.get(AIFunctionsPaths.field("id")) + ": field choices moved to the new inputs and outputs of " + m.getKey());
							}
						}
					}
					finally
					{
						uses.close();
					}
				}
				for (final JsonNode retired : pPack.path("retired"))
				{
					final String old = retired.asText();
					final Adaptation existing = functions.lookupAdaptationByPrimaryKey(functions.computePrimaryKey(new Object[] { old }));
					if (existing != null && !AIFunctionsInstaller.isLocked(existing) && !AIFunctionsInstaller.isUsed(pLibrary, old))
					{
						// not used on any table: removed with its inputs, outputs, tests and test runs, so the list shows current functions only
						AIFunctionsInstaller.deleteFunction(pContext, pLibrary, old);
						counts[2]++;
					}
					else if (existing != null && !AIFunctionsInstaller.isLocked(existing)
						&& !"RETIRED".equals(existing.getString(AIFunctionsPaths.field("status"))))
					{
						AIFunctionsInstaller.modify(pContext, existing, new Row(AIFunctionsPaths.FUNCTION, retired.asText()).set("status", "RETIRED"));
						counts[2]++;
					}
				}
			}
		});
		if (result.hasFailed())
		{
			pLog.error("[ai-functions] library seed failed: " + result.getExceptionFullMessage(Locale.ENGLISH));
			return;
		}
		pLog.info("[ai-functions] library pack " + packName + " " + version + ": " + counts[0] + " function(s) added, " + counts[1] + " upgraded, "
			+ counts[2] + " retired, " + counts[3] + " unchanged");
	}

	private static Row functionRow(final JsonNode pFn, final String pPackName, final String pVersion)
	{
		final String code = AIFunctionsInstaller.text(pFn, "code");
		final Row row = new Row(AIFunctionsPaths.FUNCTION, code).set("code", code).set("name", AIFunctionsInstaller.text(pFn, "name"))
			.set("category", AIFunctionsInstaller.text(pFn, "category")).set("status", "PUBLISHED").set("pack", pPackName).set("version", pVersion)
			.set("description", AIFunctionsInstaller.text(pFn, "description")).set("prompt", AIFunctionsInstaller.text(pFn, "prompt"))
			.set("demoTable", "/root/" + AIFunctionsInstaller.text(pFn, "table"));
		return pFn.path("number").isMissingNode() ? row : row.set("number", pFn.path("number").asText());
	}

	/** Slots (ids {@code in.<alias>}, {@code out.<field>}, {@code vout.<id>}) and test cases of a pack function. */
	private static List<Row> childRows(final JsonNode pFn)
	{
		final String code = AIFunctionsInstaller.text(pFn, "code");
		final String table = AIFunctionsInstaller.text(pFn, "table");
		final List<Row> rows = new ArrayList<>();
		int order = 0;
		for (final JsonNode in : pFn.path("inputs"))
		{
			final String alias = AIFunctionsInstaller.text(in, "alias");
			final Row slot = new Row(AIFunctionsPaths.SLOT, code, "in." + alias).set("function", code).set("slotId", "in." + alias).set("role", "INPUT")
				.set("alias", alias).set("label", in.hasNonNull("label") ? in.path("label").asText() : Labels.humanize(alias)).set("order", String.valueOf(++order))
				.set("demoField", "/root/" + table + "/" + AIFunctionsInstaller.text(in, "field"));
			rows.add(slot.set("need", in.path("required").asBoolean(true) ? "REQUIRED" : "OPTIONAL"));
		}
		for (final JsonNode out : pFn.path("outputs"))
		{
			// "field", or {"field": ..., "required": false, "label": ...}
			final String field = out.isTextual() ? out.asText() : AIFunctionsInstaller.text(out, "field");
			final Row slot = new Row(AIFunctionsPaths.SLOT, code, "out." + field).set("function", code).set("slotId", "out." + field).set("role", "OUTPUT")
				.set("alias", field).set("label", out.hasNonNull("label") ? out.path("label").asText() : Labels.humanize(field)).set("order", String.valueOf(++order))
				.set("demoField", "/root/" + table + "/" + field);
			rows.add(slot.set("need", out.path("required").asBoolean(true) ? "REQUIRED" : "OPTIONAL"));
		}
		for (final JsonNode st : pFn.path("settings"))
		{
			final String alias = AIFunctionsInstaller.text(st, "alias");
			rows.add(new Row(AIFunctionsPaths.SLOT, code, "set." + alias).set("function", code).set("slotId", "set." + alias).set("role", "VIRTUAL_INPUT")
				.set("alias", alias).set("label", AIFunctionsInstaller.text(st, "label")).set("defaultValue", AIFunctionsInstaller.text(st, "default"))
				.set("order", String.valueOf(++order)));
		}
		for (final JsonNode vo : pFn.path("virtualOutputs"))
		{
			final String id = AIFunctionsInstaller.text(vo, "id");
			rows.add(new Row(AIFunctionsPaths.SLOT, code, "vout." + id).set("function", code).set("slotId", "vout." + id).set("role", "VIRTUAL_OUTPUT")
				.set("alias", id).set("label", AIFunctionsInstaller.text(vo, "label")).set("dataType", AIFunctionsInstaller.text(vo, "dataType"))
				.set("order", String.valueOf(++order)));
		}
		for (final JsonNode tc : pFn.path("testCases"))
		{
			final String id = AIFunctionsInstaller.text(tc, "id");
			rows.add(new Row(AIFunctionsPaths.TEST_CASE, id).set("id", id).set("function", code).set("description", AIFunctionsInstaller.text(tc, "description"))
				.set("inputs", tc.path("inputs").toString()).set("expected", tc.path("expected").toString()).set("enabled", "true"));
		}
		return rows;
	}

	private static void create(final ProcedureContext pContext, final Adaptation pDataset, final Row pRow) throws OperationException
	{
		final AdaptationTable table = pDataset.getTable(pRow.table);
		final ValueContextForUpdate context = pContext.getContextForNewOccurrence(table);
		for (final String[] value : pRow.values)
		{
			context.setValueFromXsString(value[1], AIFunctionsPaths.field(value[0]));
		}
		pContext.doCreateOccurrence(context, table);
	}

	private static boolean createIfMissing(final ProcedureContext pContext, final Adaptation pDataset, final Row pRow) throws OperationException
	{
		final AdaptationTable table = pDataset.getTable(pRow.table);
		if (table.lookupAdaptationByPrimaryKey(table.computePrimaryKey(pRow.key)) != null)
		{
			return false;
		}
		AIFunctionsInstaller.create(pContext, pDataset, pRow);
		return true;
	}

	private static void modify(final ProcedureContext pContext, final Adaptation pRecord, final Row pRow) throws OperationException
	{
		final ValueContextForUpdate context = pContext.getContext(pRecord.getAdaptationName());
		for (final String[] value : pRow.values)
		{
			context.setValueFromXsString(value[1], AIFunctionsPaths.field(value[0]));
		}
		pContext.doModifyContent(pRecord, context);
	}

	/** Whether a record of "Used on tables" refers to the function. */
	private static boolean isUsed(final Adaptation pLibrary, final String pCode)
	{
		final RequestResult uses = pLibrary.getTable(AIFunctionsPaths.BINDING).createRequestResult("./function='" + pCode.replace("'", "''") + "'");
		try
		{
			return uses.nextAdaptation() != null;
		}
		finally
		{
			uses.close();
		}
	}

	private static void deleteFunction(final ProcedureContext pContext, final Adaptation pLibrary, final String pCode) throws OperationException
	{
		final String q = "./function='" + pCode.replace("'", "''") + "'";
		final List<String> runs = new ArrayList<>();
		final RequestResult r = pLibrary.getTable(AIFunctionsPaths.EVALUATION_RUN).createRequestResult(q);
		try
		{
			for (Adaptation run; (run = r.nextAdaptation()) != null;)
			{
				runs.add(run.getOccurrencePrimaryKey().format());
			}
		}
		finally
		{
			r.close();
		}
		for (final String run : runs)
		{
			AIFunctionsInstaller.deleteWhere(pContext, pLibrary.getTable(AIFunctionsPaths.EVALUATION_RESULT), "./run='" + run.replace("'", "''") + "'", null);
		}
		AIFunctionsInstaller.deleteWhere(pContext, pLibrary.getTable(AIFunctionsPaths.EVALUATION_RUN), q, null);
		AIFunctionsInstaller.deleteWhere(pContext, pLibrary.getTable(AIFunctionsPaths.TEST_CASE), q, null);
		AIFunctionsInstaller.deleteWhere(pContext, pLibrary.getTable(AIFunctionsPaths.SLOT), q, null);
		AIFunctionsInstaller.deleteWhere(pContext, pLibrary.getTable(AIFunctionsPaths.FUNCTION), "./code='" + pCode.replace("'", "''") + "'", null);
	}

	/** Deletes the records matching the filter (and whose primary key starts with the prefix, when given). */
	private static void deleteWhere(final ProcedureContext pContext, final AdaptationTable pTable, final String pXPath, final String pIdPrefix)
		throws OperationException
	{
		final List<com.onwbp.adaptation.AdaptationName> names = new ArrayList<>();
		final RequestResult result = pTable.createRequestResult(pXPath);
		try
		{
			for (Adaptation record; (record = result.nextAdaptation()) != null;)
			{
				if (pIdPrefix == null || record.getOccurrencePrimaryKey().format().startsWith(pIdPrefix))
				{
					names.add(record.getAdaptationName());
				}
			}
		}
		finally
		{
			result.close();
		}
		for (final com.onwbp.adaptation.AdaptationName name : names)
		{
			pContext.doDelete(name, false);
		}
	}

	private static void seedDemo(final AdaptationHome pHome, final Session pSession, final Adaptation pDemo, final JsonNode pPack, final LoggingCategory pLog)
	{
		final List<Row> rows = new ArrayList<>();
		final Iterator<Map.Entry<String, JsonNode>> tables = pPack.path("demo").fields();
		while (tables.hasNext())
		{
			final Map.Entry<String, JsonNode> table = tables.next();
			for (final JsonNode record : table.getValue())
			{
				final Row row = new Row(AIFunctionsPaths.table(table.getKey()), AIFunctionsInstaller.text(record, "id"));
				final Iterator<Map.Entry<String, JsonNode>> values = record.fields();
				while (values.hasNext())
				{
					final Map.Entry<String, JsonNode> value = values.next();
					final String text = value.getValue().asText();
					row.set(value.getKey(), text.isEmpty() ? null : text);
				}
				rows.add(row);
			}
		}
		AIFunctionsInstaller.addMissing(pHome, pSession, pDemo, rows, true, "demo", pLog);
	}

	/**
	 * Adds the rows whose primary key is not found. With {@code pOnlyIntoEmptyTables}, a table that already holds any
	 * record is skipped entirely (the demo belongs to the user once seeded).
	 */
	private static void addMissing(final AdaptationHome pHome, final Session pSession, final Adaptation pDataset, final List<Row> pRows,
		final boolean pOnlyIntoEmptyTables, final String pWhat, final LoggingCategory pLog)
	{
		final int[] added = { 0 };
		final ProcedureResult result = ProgrammaticService.createForSession(pSession, pHome).execute(new Procedure()
		{
			@Override
			public void execute(final ProcedureContext pContext) throws Exception
			{
				pContext.setAllPrivileges(true);
				final java.util.Map<Path, Boolean> skip = new java.util.HashMap<>();
				for (final Row row : pRows)
				{
					final AdaptationTable table = pDataset.getTable(row.table);
					final Adaptation existing = table.lookupAdaptationByPrimaryKey(table.computePrimaryKey(row.key));
					if (pOnlyIntoEmptyTables && existing != null)
					{
						// demo row already there: only fields added by a newer version and still empty are filled in
						ValueContextForUpdate update = null;
						for (final String[] value : row.values)
						{
							final Path field = AIFunctionsPaths.field(value[0]);
							if (value[1] != null && table.getTableOccurrenceRootNode().getNode(field) != null && existing.get(field) == null)
							{
								if (update == null)
								{
									update = pContext.getContext(existing.getAdaptationName());
								}
								update.setValueFromXsString(value[1], field);
							}
						}
						if (update != null)
						{
							pContext.doModifyContent(existing, update);
							added[0]++;
						}
						continue;
					}
					if (pOnlyIntoEmptyTables && skip.computeIfAbsent(row.table, t -> !AIFunctionsInstaller.isEmpty(table)).booleanValue())
					{
						continue;
					}
					if (existing != null)
					{
						continue;
					}
					final ValueContextForUpdate context = pContext.getContextForNewOccurrence(table);
					for (final String[] value : row.values)
					{
						context.setValueFromXsString(value[1], AIFunctionsPaths.field(value[0]));
					}
					pContext.doCreateOccurrence(context, table);
					added[0]++;
				}
			}
		});
		if (result.hasFailed())
		{
			pLog.error("[ai-functions] " + pWhat + " seed failed: " + result.getExceptionFullMessage(Locale.ENGLISH));
			return;
		}
		pLog.info("[ai-functions] " + pWhat + " seed: " + added[0] + " row(s) added or completed");
	}

	private static boolean isEmpty(final AdaptationTable pTable)
	{
		final RequestResult result = pTable.createRequest().execute();
		try
		{
			return result.isEmpty();
		}
		finally
		{
			result.close();
		}
	}

	/**
	 * "Keep local changes" of a function. False when the field is not in the data model yet: EBX keeps a module's
	 * compiled models until a restart, so a hot redeploy can run this code against the previous model.
	 */
	private static boolean isLocked(final Adaptation pFunction)
	{
		try
		{
			return Boolean.TRUE.equals(pFunction.get(AIFunctionsPaths.field("locked")));
		}
		catch (final com.orchestranetworks.schema.PathAccessException ex)
		{
			return false;
		}
	}

	static String text(final JsonNode pNode, final String pField)
	{
		final JsonNode value = pNode.get(pField);
		return value == null || value.isNull() ? null : value.asText();
	}
}
