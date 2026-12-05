package com.on.ebx.aifunctions;

import com.orchestranetworks.schema.Path;

/** Names and paths of the ebx-ai-functions module: one dataspace holding the library dataset and the demo dataset. */
public final class AIFunctionsPaths
{
	public static final String MODULE_NAME = "ebx-ai-functions";
	public static final String VERSION = "1.0.0";

	public static final String DATASPACE_LABEL = "AI Functions";
	public static final String LIBRARY_LABEL = "AI Function Library";
	public static final String DEMO_LABEL = "AI Function Demo";

	/** Dataspace key, overridable with -Debx.aifunctions.dataspace (a customer may already use the name). */
	public static final String DATASPACE = System.getProperty("ebx.aifunctions.dataspace", "AIFunctions");
	public static final String LIBRARY_DATASET = "AIFunctionLibrary";
	public static final String DEMO_DATASET = "AIFunctionDemo";

	public static final String LIBRARY_MODEL = "/WEB-INF/ebx/schemas/AIFunctionLibrary.xsd";
	public static final String DEMO_MODEL = "/WEB-INF/ebx/schemas/AIFunctionDemo.xsd";

	/** The function pack shipped in the module's classes. */
	public static final String PACK_RESOURCE = "/com/on/ebx/aifunctions/pack/pack-v1.json";

	public static final Path FUNCTION = Path.parse("/root/Function");
	public static final Path SLOT = Path.parse("/root/Slot");
	public static final Path TEST_CASE = Path.parse("/root/TestCase");
	public static final Path BINDING = Path.parse("/root/Binding");
	public static final Path EVALUATION_RUN = Path.parse("/root/EvaluationRun");
	public static final Path EVALUATION_RESULT = Path.parse("/root/EvaluationResult");
	public static final Path SETTINGS = Path.parse("/root/Settings");

	/** Folder of the module under the EBX home: backups of the files it changes, and a log of those changes. */
	public static java.io.File homeFolder()
	{
		return new java.io.File(System.getProperty("ebx.home", "."), "ai-functions");
	}

	/**
	 * Whether EBX runs in development mode (backend.mode=development in ebx.properties): only then can data models in
	 * modules be refreshed without a restart.
	 */
	public static boolean developmentMode()
	{
		final String explicit = System.getProperty("ebx.properties");
		final java.io.File file = explicit != null ? new java.io.File(explicit) : new java.io.File(System.getProperty("ebx.home", "."), "ebx.properties");
		final java.util.Properties p = new java.util.Properties();
		try (java.io.InputStream in = new java.io.FileInputStream(file))
		{
			p.load(in);
		}
		catch (final java.io.IOException ex)
		{
			return false;
		}
		return "development".equalsIgnoreCase(p.getProperty("backend.mode", "").trim());
	}

	private AIFunctionsPaths()
	{
	}

	/** A field of a record: {@code ./name}. */
	public static Path field(final String pName)
	{
		return Path.parse("./" + pName);
	}

	/** A table of a dataset: {@code /root/name}. */
	public static Path table(final String pName)
	{
		return Path.parse("/root/" + pName);
	}
}
