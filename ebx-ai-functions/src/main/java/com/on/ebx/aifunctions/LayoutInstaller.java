package com.on.ebx.aifunctions;

import java.io.InputStream;
import java.util.Date;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.onwbp.adaptation.Adaptation;
import com.onwbp.adaptation.AdaptationHome;
import com.onwbp.adaptation.AdaptationName;
import com.onwbp.adaptation.AdaptationTable;
import com.onwbp.adaptation.RequestResult;
import com.orchestranetworks.instance.HomeKey;
import com.orchestranetworks.instance.Repository;
import com.orchestranetworks.schema.Path;
import com.orchestranetworks.schema.PathAccessException;
import com.orchestranetworks.schema.SchemaLocation;
import com.orchestranetworks.service.LoggingCategory;
import com.orchestranetworks.service.Procedure;
import com.orchestranetworks.service.ProcedureContext;
import com.orchestranetworks.service.ProcedureResult;
import com.orchestranetworks.service.ProgrammaticService;
import com.orchestranetworks.service.Session;
import com.orchestranetworks.service.ValueContextForUpdate;

/**
 * Installs the module's record forms in the Layout Designer: one {@code FormLayout} row per table of the library and demo
 * models (dataspace and dataset {@code LayoutDesigner}, table {@code /root/FormLayout}), read from
 * {@code com/on/ebx/aifunctions/layouts/<Model>.<Table>.json}. The models declare
 * {@code com.on.ebx.layout.runtime.ConfigurableForm} as record form, which renders these rows.
 * <p>
 * A row is created when the table has none. A row this module wrote (label ending with {@code (ebx-ai-functions rN)}) is
 * replaced when the packaged revision is newer. A row changed in the Designer under another label is never touched.
 * Without the Layout Designer, nothing is written and the forms fall back to the default EBX form.
 */
final class LayoutInstaller
{
	static final String DATASPACE = "LayoutDesigner";
	static final String DATASET = "LayoutDesigner";
	static final Path FORM_LAYOUT = Path.parse("/root/FormLayout");
	private static final Pattern OURS = Pattern.compile("\\(ebx-ai-functions r(\\d+)\\)$");

	static final String[][] LAYOUTS = { { "AIFunctionLibrary", "Function" }, { "AIFunctionLibrary", "Slot" }, { "AIFunctionLibrary", "TestCase" },
		{ "AIFunctionLibrary", "Binding" }, { "AIFunctionLibrary", "EvaluationRun" }, { "AIFunctionLibrary", "EvaluationResult" },
		{ "AIFunctionDemo", "Company" }, { "AIFunctionDemo", "Product" }, { "AIFunctionDemo", "Person" }, { "AIFunctionDemo", "Note" } };

	private LayoutInstaller()
	{
	}

	static void install(final Repository pRepository, final Session pSession, final String pModuleName, final LoggingCategory pLog)
	{
		final AdaptationHome home = pRepository.lookupHome(HomeKey.forBranchName(LayoutInstaller.DATASPACE));
		final Adaptation designer = home == null ? null : home.findAdaptationOrNull(AdaptationName.forName(LayoutInstaller.DATASET));
		if (designer == null)
		{
			pLog.info("[ai-functions] Layout Designer not installed: the record forms use the default EBX layout");
			return;
		}
		final int[] counts = new int[3]; // created, updated, kept
		final ProcedureResult result = ProgrammaticService.createForSession(pSession, home).execute(new Procedure()
		{
			@Override
			public void execute(final ProcedureContext pContext) throws Exception
			{
				pContext.setAllPrivileges(true);
				final AdaptationTable table = designer.getTable(LayoutInstaller.FORM_LAYOUT);
				for (final String[] l : LayoutInstaller.LAYOUTS)
				{
					final String model = l[0];
					final String tablePath = "/root/" + l[1];
					final ObjectNode layout = LayoutInstaller.read(model + "." + l[1] + ".json");
					if (layout == null)
					{
						continue;
					}
					final int revision = layout.path("x-revision").asInt(1);
					layout.remove("x-revision");
					final String urn = SchemaLocation.forPathInModule("/WEB-INF/ebx/schemas/" + model + ".xsd", pModuleName).format();
					layout.put("model", urn);
					final String label = layout.path("name").asText(l[1]) + " (ebx-ai-functions r" + revision + ")";
					Adaptation existing = null;
					final RequestResult rows = table.createRequestResult("./model='" + urn.replace("'", "''") + "' and ./table='" + tablePath + "'");
					try
					{
						existing = rows.nextAdaptation();
					}
					finally
					{
						rows.close();
					}
					if (existing == null)
					{
						final ValueContextForUpdate v = pContext.getContextForNewOccurrence(table);
						LayoutInstaller.fill(v, urn, tablePath, layout, label, 1);
						pContext.doCreateOccurrence(v, table);
						counts[0]++;
						continue;
					}
					final String current = existing.getString(Path.parse("./label"));
					final Matcher m = LayoutInstaller.OURS.matcher(current == null ? "" : current);
					if (m.find() && Integer.parseInt(m.group(1)) < revision)
					{
						final Object version = existing.get(Path.parse("./version"));
						final ValueContextForUpdate v = pContext.getContext(existing.getAdaptationName());
						LayoutInstaller.fill(v, urn, tablePath, layout, label, version instanceof Number ? ((Number) version).intValue() + 1 : 1);
						pContext.doModifyContent(existing, v);
						counts[1]++;
					}
					else
					{
						counts[2]++;
					}
				}
			}
		});
		if (result.hasFailed())
		{
			pLog.error("[ai-functions] layouts not installed: " + result.getExceptionFullMessage(Locale.ENGLISH));
			return;
		}
		pLog.info("[ai-functions] Layout Designer forms: " + counts[0] + " created, " + counts[1] + " updated, " + counts[2] + " kept");
	}

	static final Path EXPLORER_LAYOUT = Path.parse("/root/ExplorerLayout");

	/**
	 * Installs or upgrades the AI functions explorer (a Layout Designer explorer on the Function table) and returns its id,
	 * or null when the Layout Designer is not installed. Same rule as the forms: a row we wrote is replaced by a newer
	 * revision; a row an administrator renamed is left as it is.
	 */
	static Integer installExplorer(final Repository pRepository, final Session pSession, final String pModuleName, final LoggingCategory pLog)
	{
		final AdaptationHome home = pRepository.lookupHome(HomeKey.forBranchName(LayoutInstaller.DATASPACE));
		final Adaptation designer = home == null ? null : home.findAdaptationOrNull(AdaptationName.forName(LayoutInstaller.DATASET));
		if (designer == null || designer.getSchemaNode().getNode(LayoutInstaller.EXPLORER_LAYOUT) == null)
		{
			return null;
		}
		ObjectNode read;
		try
		{
			read = LayoutInstaller.read("AIFunctionLibrary.Function.explorer.json");
		}
		catch (final Exception ex)
		{
			pLog.error("[ai-functions] explorer definition unreadable: " + ex);
			return null;
		}
		final ObjectNode explorer = read;
		if (explorer == null)
		{
			return null;
		}
		final int revision = explorer.path("x-revision").asInt(1);
		final String name = explorer.path("x-label").asText("AI functions");
		explorer.remove("x-revision");
		explorer.remove("x-label");
		final String urn = SchemaLocation.forPathInModule("/WEB-INF/ebx/schemas/AIFunctionLibrary.xsd", pModuleName).format();
		final String label = name + " (ebx-ai-functions r" + revision + ")";
		final Integer[] id = { null };
		final String[] what = { "kept" };
		final ProcedureResult result = ProgrammaticService.createForSession(pSession, home).execute(new Procedure()
		{
			@Override
			public void execute(final ProcedureContext pContext) throws Exception
			{
				pContext.setAllPrivileges(true);
				final AdaptationTable table = designer.getTable(LayoutInstaller.EXPLORER_LAYOUT);
				Adaptation ours = null;
				Adaptation renamed = null;
				final RequestResult rows = table.createRequestResult("./model='" + urn.replace("'", "''") + "' and ./table='/root/Function'");
				try
				{
					for (Adaptation r; (r = rows.nextAdaptation()) != null;)
					{
						final String l = r.getString(Path.parse("./label"));
						if (l != null && LayoutInstaller.OURS.matcher(l).find())
						{
							ours = r;
						}
						else if (renamed == null)
						{
							renamed = r;
						}
					}
				}
				finally
				{
					rows.close();
				}
				if (ours == null && renamed != null)
				{
					id[0] = (Integer) renamed.get(Path.parse("./id"));
					return;
				}
				if (ours == null)
				{
					final ValueContextForUpdate v = pContext.getContextForNewOccurrence(table);
					LayoutInstaller.fill(v, urn, "/root/Function", explorer, label, 1);
					id[0] = (Integer) pContext.doCreateOccurrence(v, table).get(Path.parse("./id"));
					what[0] = "created";
					return;
				}
				id[0] = (Integer) ours.get(Path.parse("./id"));
				final Matcher m = LayoutInstaller.OURS.matcher(ours.getString(Path.parse("./label")));
				if (m.find() && Integer.parseInt(m.group(1)) < revision)
				{
					final Object version = ours.get(Path.parse("./version"));
					final ValueContextForUpdate v = pContext.getContext(ours.getAdaptationName());
					LayoutInstaller.fill(v, urn, "/root/Function", explorer, label, version instanceof Number ? ((Number) version).intValue() + 1 : 1);
					pContext.doModifyContent(ours, v);
					what[0] = "updated";
				}
			}
		});
		if (result.hasFailed())
		{
			pLog.error("[ai-functions] explorer not installed: " + result.getExceptionFullMessage(Locale.ENGLISH));
			return null;
		}
		pLog.info("[ai-functions] AI functions explorer " + what[0] + " (id " + id[0] + ")");
		return id[0];
	}

	private static void fill(final ValueContextForUpdate pValues, final String pUrn, final String pTable, final ObjectNode pLayout, final String pLabel,
		final int pVersion)
	{
		pValues.setValue(pUrn, Path.parse("./model"));
		pValues.setValue(pTable, Path.parse("./table"));
		pValues.setValue(Boolean.TRUE, Path.parse("./active"));
		pValues.setValue(pLayout.toString(), Path.parse("./layout"));
		pValues.setValue(Integer.valueOf(pVersion), Path.parse("./version"));
		pValues.setValue(pLabel, Path.parse("./label"));
		try
		{
			pValues.setValue("ebx-ai-functions", Path.parse("./updatedBy"));
			pValues.setValue(new Date(), Path.parse("./updatedOn"));
		}
		catch (final PathAccessException | ClassCastException ex)
		{
			// older Designer models: no audit fields
		}
	}

	private static ObjectNode read(final String pName) throws Exception
	{
		try (InputStream in = LayoutInstaller.class.getResourceAsStream("/com/on/ebx/aifunctions/layouts/" + pName))
		{
			return in == null ? null : (ObjectNode) AIFunctionsInstaller.MAPPER.readTree(in);
		}
	}
}
