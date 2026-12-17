package com.on.ebx.aifunctions;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * "Download a package for the data model administrator": the second way to put a function on a table, for when the
 * data model must not be changed from this screen (SaaS, a module that is read-only, a change process). The package is
 * the whole data model with this function added to its AI Assistant file:
 * <ul>
 * <li>data model assistant model: the model's own export (made by the page with the user's EBX rights: the XSD and one
 * XML per extension), with {@code <Model>_@assistant.xml} merged. It is the archive the data model's "Import data model"
 * service takes, followed by a publication;</li>
 * <li>model in a module: the XSD and its companion files ({@code <Model>_*.xml}) from the module folder, the AI
 * Assistant file merged, and a README saying where the files go.</li>
 * </ul>
 * Nothing is changed on the server.
 */
final class ModelPackage
{
	/** A zip of at most this size is read (a data model export is a few hundred kB at most). */
	static final int MAX_BYTES = 20 * 1024 * 1024;

	static final class Result
	{
		byte[] zip;
		String fileName;
		String assistantEntry;
		int functionId;
		boolean replaced;
		final List<String> entries = new ArrayList<>();
	}

	private ModelPackage()
	{
	}

	/** The package of a data model assistant model, from the model's export (the zip the page downloaded). */
	static Result forDma(final Assignment pA, final byte[] pExport, final String pModel) throws IOException
	{
		final Map<String, byte[]> files = ModelPackage.unzip(pExport);
		String xsd = null;
		for (final String name : files.keySet())
		{
			if (name.endsWith(".xsd") && name.indexOf('/') < 0)
			{
				if (xsd != null)
				{
					throw new IllegalArgumentException("The export holds more than one XSD: " + xsd + ", " + name + ".");
				}
				xsd = name;
			}
		}
		if (xsd == null)
		{
			throw new IllegalArgumentException("The export holds no data model (XSD) at its root.");
		}
		final String base = xsd.substring(0, xsd.length() - 4);
		final String model = pModel == null || pModel.isEmpty() ? null : pModel;
		if (model != null && !base.equals(model))
		{
			throw new IllegalArgumentException("The export is of data model " + base + ", not " + model + ".");
		}
		final String entry = base + "_@assistant.xml";
		final byte[] old = files.get(entry);
		final AssistantXml.Merge merge = AssistantXml.mergeForPackage(old == null ? null : new String(old, StandardCharsets.UTF_8), pA.id,
			"INSTALLED".equals(pA.status) || "EXPORTED".equals(pA.status) ? pA.installedId : null, pA.function,
			pA.mapping, pA.target, pA.llm, pA.temperature);
		files.put(entry, merge.text.getBytes(StandardCharsets.UTF_8));
		final Result r = new Result();
		r.assistantEntry = entry;
		r.functionId = merge.functionId;
		r.replaced = merge.replaced;
		r.fileName = base + "_with-" + pA.function.code + "_" + ModelPackage.stamp() + ".zip";
		r.zip = ModelPackage.zip(files, r.entries);
		return r;
	}

	/** The package of a model in a module: the XSD and its companion files from the module folder, plus a README. */
	static Result forModule(final Assignment pA, final Locale pLocale) throws IOException
	{
		final File xsd = pA.target.xsdFile();
		if (xsd == null || !xsd.isFile())
		{
			throw new IllegalStateException("The data model's files cannot be read on this server (" + pA.target.modelDescription()
				+ "): the package can only be made where the module is unpacked. Ask for the module's sources.");
		}
		if (pA.merge == null)
		{
			throw new IllegalStateException("The function cannot be written for this table yet: see the problems above.");
		}
		final String base = xsd.getName().replaceFirst("\\.xsd$", "");
		final Map<String, byte[]> files = new LinkedHashMap<>();
		files.put(xsd.getName(), Files.readAllBytes(xsd.toPath()));
		final File[] companions = xsd.getParentFile().listFiles((pDir, pName) -> pName.startsWith(base + "_") && pName.endsWith(".xml"));
		if (companions != null)
		{
			Arrays.sort(companions);
			for (final File f : companions)
			{
				files.put(f.getName(), Files.readAllBytes(f.toPath()));
			}
		}
		final String entry = base + "_@assistant.xml";
		files.put(entry, pA.merge.text.getBytes(StandardCharsets.UTF_8));
		files.put("README.txt", ModelPackage.readmeModule(pA, base, entry, pLocale).getBytes(StandardCharsets.UTF_8));
		final Result r = new Result();
		r.assistantEntry = entry;
		r.functionId = pA.merge.functionId;
		r.replaced = pA.merge.replaced;
		r.fileName = base + "_with-" + pA.function.code + "_" + ModelPackage.stamp() + ".zip";
		r.zip = ModelPackage.zip(files, r.entries);
		return r;
	}

	private static String readmeModule(final Assignment pA, final String pBase, final String pEntry, final Locale pLocale)
	{
		final Labels.Llm llm = Labels.llm(pA.record.getHome().getRepository(), pA.llm);
		final String moduleName = pA.target.schema.getModuleName();
		final String path = pA.target.schema.getPathInModule();
		final String folder = path == null || path.lastIndexOf('/') < 0 ? "WEB-INF/ebx/schemas" : path.substring(0, path.lastIndexOf('/')).replaceFirst("^/", "");
		return "AI Functions for ON EBX - package for the data model administrator\r\n"
			+ "=====================================================================\r\n\r\n"
			+ "Function : " + pA.function.name + " (" + pA.function.code + ")\r\n"
			+ "Table    : " + pA.tableLabel + " (" + pA.target.tablePath + ")\r\n"
			+ "Dataset  : " + pA.datasetLabel + ", dataspace " + pA.dataspaceLabel + "\r\n"
			+ "Model    : " + pBase + ".xsd in module " + moduleName + " (" + path + ")\r\n"
			+ "AI model : " + llm.display() + " (id " + pA.llm + " in the AI Assistant administration of the EBX where this package was made)\r\n"
			+ "Made     : " + new SimpleDateFormat("yyyy-MM-dd HH:mm z", Locale.ENGLISH).format(new Date()) + "\r\n\r\n"
			+ "What changed\r\n------------\r\n"
			+ "Only " + pEntry + ": the function is " + (pA.merge.replaced ? "updated as" : "added as") + " AI Assistant function " + pA.merge.functionId
			+ ", between the comments \"ebx-ai-functions binding " + pA.id + "\". Every other file is a copy of the module's\r\n"
			+ "current file, so the package can be compared with the module's sources.\r\n\r\n"
			+ "How to apply it\r\n---------------\r\n"
			+ "1. In the module's sources, replace " + folder + "/" + pEntry + " with the one in this package\r\n"
			+ "   (or merge the block between the ebx-ai-functions comments if the file changed since).\r\n"
			+ "2. Build and deploy the module the usual way (on SaaS: through your release process).\r\n"
			+ "3. Check that the AI model id above exists in Administration > AI Assistant > Language models of that EBX;\r\n"
			+ "   if not, change <LLM> in the function to the id of the model to use there.\r\n"
			+ "4. Open a record of the " + pA.tableLabel + " table, then Actions > AI Assistant.\r\n\r\n"
			+ "The fields read and filled by the function are listed in its <inputFields> and <outputFields>; the user reviews\r\n"
			+ "each suggestion before it is saved.\r\n";
	}

	/** The steps shown on the page for a data model assistant package. */
	static String howToDma(final Assignment pA)
	{
		return "In the Data Model Assistant: open the data model “" + pA.publication() + "”, Actions › Import data model › From a local document, choose this zip, then publish the data model. "
			+ "Importing replaces the whole model with the package: make the package just before importing, so that no other change to the model is lost.";
	}

	static Map<String, byte[]> unzip(final byte[] pZip) throws IOException
	{
		final Map<String, byte[]> files = new LinkedHashMap<>();
		long total = 0;
		try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(pZip), StandardCharsets.UTF_8))
		{
			for (ZipEntry e; (e = in.getNextEntry()) != null;)
			{
				if (e.isDirectory())
				{
					continue;
				}
				if (e.getName().contains("..") || e.getName().startsWith("/"))
				{
					throw new IllegalArgumentException("Unexpected entry in the export: " + e.getName());
				}
				final ByteArrayOutputStream b = new ByteArrayOutputStream();
				final byte[] buf = new byte[8192];
				for (int n; (n = in.read(buf)) > 0;)
				{
					total += n;
					if (total > ModelPackage.MAX_BYTES)
					{
						throw new IllegalArgumentException("The export is larger than expected.");
					}
					b.write(buf, 0, n);
				}
				files.put(e.getName(), b.toByteArray());
			}
		}
		if (files.isEmpty())
		{
			throw new IllegalArgumentException("The export is empty or is not a zip file.");
		}
		return files;
	}

	private static byte[] zip(final Map<String, byte[]> pFiles, final List<String> pNames) throws IOException
	{
		final ByteArrayOutputStream b = new ByteArrayOutputStream();
		try (ZipOutputStream out = new ZipOutputStream(b, StandardCharsets.UTF_8))
		{
			for (final Map.Entry<String, byte[]> f : pFiles.entrySet())
			{
				out.putNextEntry(new ZipEntry(f.getKey()));
				out.write(f.getValue());
				out.closeEntry();
				pNames.add(f.getKey());
			}
		}
		return b.toByteArray();
	}

	private static String stamp()
	{
		return new SimpleDateFormat("yyyyMMdd-HHmm", Locale.ROOT).format(new Date());
	}
}
