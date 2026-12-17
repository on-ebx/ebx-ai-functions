package com.on.ebx.aifunctions;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Builds the AI Assistant definition of a function bound to a table (the {@code assistanceFunctions} element of the
 * assistant data-model extension) and merges it into an existing {@code <Model>_@assistant.xml} text.
 * <p>
 * The merge is a text insertion between two comment markers that name the binding, before {@code </root>}: every function
 * already in the file is kept byte for byte, ids included. Exporting the same binding again replaces its own block only.
 */
final class AssistantXml
{
	private static final Pattern FUNCTION = Pattern.compile("<assistanceFunctions>\\s*<id>(\\d+)</id>(.*?)</assistanceFunctions>", Pattern.DOTALL);
	private static final Pattern LABEL = Pattern.compile("<locale>en_US</locale>\\s*<label>(.*?)</label>", Pattern.DOTALL);

	/** A function already declared in the file. */
	static final class Existing
	{
		final int id;
		final String label;
		final boolean ours;
		/** The table the function is on (one file holds the functions of every table of the model). */
		String tablePath;

		Existing(final int pId, final String pLabel, final boolean pOurs)
		{
			this.id = pId;
			this.label = pLabel;
			this.ours = pOurs;
		}
	}

	/** What the merge produced. */
	static final class Merge
	{
		String text;
		int functionId;
		boolean replaced;
		/** The function replaced was found by its name or id, not by this use's markers. */
		boolean adopted;
		final List<Existing> existing = new ArrayList<>();
	}

	private AssistantXml()
	{
	}

	static String begin(final int pBinding)
	{
		return "<!-- ebx-ai-functions binding " + pBinding + ": begin -->";
	}

	static String end(final int pBinding)
	{
		return "<!-- ebx-ai-functions binding " + pBinding + ": end -->";
	}

	/**
	 * Checks a binding before generating anything. Returns the problems (empty = ready): unmapped slots, fields missing
	 * from the table, virtual outputs whose id clashes with an output field name.
	 */
	static List<String> problems(final FunctionDef pFunction, final Map<String, String> pMapping, final TargetTable pTable)
	{
		final List<String> problems = new ArrayList<>();
		for (final FunctionDef.Slot slot : pFunction.slots)
		{
			if (!slot.isMapped())
			{
				continue;
			}
			final String path = pMapping.get(slot.slotId);
			if (path == null || path.isEmpty())
			{
				if (slot.required)
				{
					problems.add((slot.isInput() ? "Input" : "Output") + " '" + slot.alias + "' is not mapped to a field of the table.");
				}
			}
			else if (pTable.byPath(path) == null)
			{
				problems.add("'" + path + "' (for " + slot.alias + ") is not a field of " + pTable.tablePath + ".");
			}
		}
		// the AI Assistant fills each field once: two answers cannot go into the same field
		final Map<String, String> filledBy = new LinkedHashMap<>();
		for (final FunctionDef.Slot out : pFunction.outputs())
		{
			final String path = pMapping.get(out.slotId);
			if (path != null && !path.isEmpty())
			{
				final String other = filledBy.put(path, Labels.of(out));
				if (other != null)
				{
					final TargetTable.Field f = pTable.byPath(path);
					problems.add("'" + other + "' and '" + Labels.of(out) + "' would both fill " + (f == null ? path : f.name)
						+ ": choose another field for one of them, or Not used on this table.");
				}
			}
		}
		return problems;
	}

	/** Whether an input or output is used on the table (an optional one may be left out). */
	static boolean used(final FunctionDef.Slot pSlot, final Map<String, String> pMapping)
	{
		final String path = pMapping.get(pSlot.slotId);
		return path != null && !path.isEmpty();
	}

	/** The value of a setting on the table: the one chosen, else the function's default. */
	static String setting(final FunctionDef.Slot pSlot, final Map<String, String> pMapping)
	{
		final String v = pMapping.get(pSlot.mappingKey());
		if (v != null && !v.trim().isEmpty())
		{
			return v.trim();
		}
		return pSlot.defaultValue == null ? "" : pSlot.defaultValue;
	}

	/**
	 * The instructions for one use of the function: lines that name an input left out (${alias}) or an output left out
	 * ("- alias:") are dropped, and settings (${alias}) are replaced by their value.
	 */
	static String fill(final String pPrompt, final FunctionDef pFunction, final java.util.Set<String> pAbsentInputs, final java.util.Set<String> pAbsentOutputs,
		final Map<String, String> pSettings)
	{
		final StringBuilder b = new StringBuilder();
		for (final String line : (pPrompt == null ? "" : pPrompt).split("\n", -1))
		{
			boolean drop = false;
			for (final String a : pAbsentInputs)
			{
				drop |= line.contains("${" + a + "}");
			}
			for (final String o : pAbsentOutputs)
			{
				drop |= Pattern.compile("^\\s*-\\s*" + Pattern.quote(o) + "\\s*:").matcher(line).find();
			}
			if (!drop)
			{
				b.append(line).append('\n');
			}
		}
		String text = b.length() > 0 ? b.substring(0, b.length() - 1) : "";
		for (final Map.Entry<String, String> e : pSettings.entrySet())
		{
			text = text.replace("${" + e.getKey() + "}", e.getValue());
		}
		return text;
	}

	/** {@link #fill} for a table: inputs and outputs not mapped are left out, settings take the table's values. */
	static String fill(final FunctionDef pFunction, final Map<String, String> pMapping)
	{
		final java.util.Set<String> absentIn = new java.util.LinkedHashSet<>();
		final java.util.Set<String> absentOut = new java.util.LinkedHashSet<>();
		final Map<String, String> settings = new LinkedHashMap<>();
		for (final FunctionDef.Slot s : pFunction.slots)
		{
			if (s.isInput() && !AssistantXml.used(s, pMapping))
			{
				absentIn.add(s.alias);
			}
			else if (s.isOutput() && !AssistantXml.used(s, pMapping))
			{
				absentOut.add(s.alias);
			}
			else if (s.isSetting())
			{
				settings.put(s.alias, AssistantXml.setting(s, pMapping));
			}
		}
		return AssistantXml.fill(pFunction.prompt, pFunction, absentIn, absentOut, settings);
	}

	/** The output name the model sees for a slot: the leaf name of the target field. */
	static Map<String, String> outputNames(final FunctionDef pFunction, final Map<String, String> pMapping, final TargetTable pTable)
	{
		final Map<String, String> names = new LinkedHashMap<>();
		for (final FunctionDef.Slot out : pFunction.outputs())
		{
			if (!AssistantXml.used(out, pMapping))
			{
				continue;
			}
			final TargetTable.Field f = pTable.byPath(pMapping.getOrDefault(out.slotId, ""));
			names.put(out.alias, f == null ? out.alias : f.name);
		}
		return names;
	}

	/** Virtual output ids, renamed when one clashes with the name of an output field of the target table. */
	static Map<String, String> virtualIds(final FunctionDef pFunction, final Map<String, String> pOutputNames)
	{
		final Map<String, String> ids = new LinkedHashMap<>();
		for (final FunctionDef.Slot v : pFunction.virtualOutputs())
		{
			String id = v.alias;
			if (pOutputNames.containsValue(id))
			{
				id = "ai_" + id;
			}
			ids.put(v.alias, id);
		}
		return ids;
	}

	/** The prompt adapted to the table: output slot names replaced by the target field names. */
	/** The instructions, with the length limit of each target field the AI fills in. */
	static String prompt(final FunctionDef pFunction, final Map<String, String> pMapping, final TargetTable pTable)
	{
		final Map<String, String> outputNames = AssistantXml.outputNames(pFunction, pMapping, pTable);
		String prompt = AssistantXml.prompt(AssistantXml.fill(pFunction, pMapping), outputNames, AssistantXml.virtualIds(pFunction, outputNames));
		final java.util.List<String> limits = new java.util.ArrayList<>();
		for (final FunctionDef.Slot out : pFunction.outputs())
		{
			final TargetTable.Field f = pTable.byPath(pMapping.getOrDefault(out.slotId, ""));
			if (f != null && f.maxLength != null && f.maxLength.intValue() > 0)
			{
				limits.add(f.name + ": at most " + f.maxLength + " characters");
			}
		}
		if (!limits.isEmpty())
		{
			prompt = prompt + "\nLength limits: " + String.join("; ", limits) + ".";
		}
		return prompt;
	}

	static String prompt(final String pPrompt, final Map<String, String> pOutputNames, final Map<String, String> pVirtualIds)
	{
		String prompt = pPrompt;
		final Map<String, String> renames = new LinkedHashMap<>(pOutputNames);
		renames.putAll(pVirtualIds);
		for (final Map.Entry<String, String> e : renames.entrySet())
		{
			if (!e.getKey().equals(e.getValue()))
			{
				if (e.getKey().matches("[a-z]+"))
				{
					// a plain word (city, email, country): renamed only where it names the answer ("- city:"), never in the sentences
					prompt = Pattern.compile("(?m)^(\\s*-\\s*)" + Pattern.quote(e.getKey()) + "(\\s*:)").matcher(prompt)
						.replaceAll("$1" + Matcher.quoteReplacement(e.getValue()) + "$2");
				}
				else
				{
					// a technical name (postalCode, addressLine1): whole words only, never inside a ${placeholder}
					prompt = prompt.replaceAll("(?<![\\w${])" + Pattern.quote(e.getKey()) + "(?![\\w}])", Matcher.quoteReplacement(e.getValue()));
				}
			}
		}
		// safeguard: the AI Assistant maps the answer by field name, so every output must be named in the instructions
		final java.util.List<String> missing = new java.util.ArrayList<>();
		for (final String name : renames.values())
		{
			if (!Pattern.compile("(?<![\\w${])" + Pattern.quote(name) + "(?![\\w}])").matcher(prompt).find())
			{
				missing.add(name);
			}
		}
		if (!missing.isEmpty())
		{
			prompt = prompt + "\nAnswer with: " + String.join(", ", missing) + ".";
		}
		return prompt;
	}

	/** The assistanceFunctions element (indented for a file), without markers. */
	static String element(final int pId, final FunctionDef pFunction, final Map<String, String> pMapping, final TargetTable pTable, final String pLlm,
		final BigDecimal pTemperature)
	{
		final Map<String, String> outputNames = AssistantXml.outputNames(pFunction, pMapping, pTable);
		final Map<String, String> virtualIds = AssistantXml.virtualIds(pFunction, outputNames);
		final StringBuilder x = new StringBuilder();
		final String i = "    ";
		x.append(i).append("<assistanceFunctions>\n");
		x.append(i).append("    <id>").append(pId).append("</id>\n");
		x.append(i).append("    <tablePath>").append(Html.esc(pTable.tablePath)).append("</tablePath>\n");
		AssistantXml.label(x, i + "    ", pFunction.name, pFunction.description);
		x.append(i).append("    <enabled>true</enabled>\n");
		x.append(i).append("    <LLM>").append(Html.esc(pLlm)).append("</LLM>\n");
		for (final FunctionDef.Slot in : pFunction.inputs())
		{
			if (!AssistantXml.used(in, pMapping))
			{
				continue;
			}
			x.append(i).append("    <inputFields>\n");
			x.append(i).append("        <field>").append(Html.esc(pMapping.get(in.slotId))).append("</field>\n");
			x.append(i).append("        <alias>").append(Html.esc(in.alias)).append("</alias>\n");
			x.append(i).append("    </inputFields>\n");
		}
		for (final FunctionDef.Slot out : pFunction.outputs())
		{
			if (!AssistantXml.used(out, pMapping))
			{
				continue;
			}
			x.append(i).append("    <outputFields>\n");
			x.append(i).append("        <field>").append(Html.esc(pMapping.get(out.slotId))).append("</field>\n");
			x.append(i).append("    </outputFields>\n");
		}
		for (final FunctionDef.Slot v : pFunction.virtualOutputs())
		{
			x.append(i).append("    <virtualOutputFields>\n");
			x.append(i).append("        <id>").append(Html.esc(virtualIds.get(v.alias))).append("</id>\n");
			x.append(i).append("        <dataType>").append(Html.esc(v.dataType)).append("</dataType>\n");
			AssistantXml.label(x, i + "        ", Labels.of(v), null);
			x.append(i).append("    </virtualOutputFields>\n");
		}
		x.append(i).append("    <prompt>").append(Html.esc(AssistantXml.prompt(pFunction, pMapping, pTable)).replace("&#39;", "'").replace("&quot;", "\""))
			.append("</prompt>\n");
		if (pTemperature != null)
		{
			x.append(i).append("    <advanced_configuration>\n");
			x.append(i).append("        <temperature>").append(pTemperature.toPlainString()).append("</temperature>\n");
			x.append(i).append("    </advanced_configuration>\n");
		}
		x.append(i).append("</assistanceFunctions>\n");
		return x.toString();
	}

	private static void label(final StringBuilder pX, final String pIndent, final String pLabel, final String pDescription)
	{
		pX.append(pIndent).append("<localizedLabelAndDescription>\n");
		pX.append(pIndent).append("    <localizedDocumentations>\n");
		pX.append(pIndent).append("        <locale>en_US</locale>\n");
		pX.append(pIndent).append("        <label>").append(Html.esc(pLabel)).append("</label>\n");
		if (pDescription != null && !pDescription.isEmpty())
		{
			pX.append(pIndent).append("        <description>").append(Html.esc(pDescription)).append("</description>\n");
		}
		pX.append(pIndent).append("    </localizedDocumentations>\n");
		pX.append(pIndent).append("</localizedLabelAndDescription>\n");
	}

	/** The functions declared in a file, flagging those this binding wrote. */
	static List<Existing> existing(final String pText, final int pBinding)
	{
		final List<Existing> list = new ArrayList<>();
		if (pText == null)
		{
			return list;
		}
		final String own = AssistantXml.ownBlock(pText, pBinding);
		final Matcher m = AssistantXml.FUNCTION.matcher(pText);
		while (m.find())
		{
			final Matcher l = AssistantXml.LABEL.matcher(m.group(2));
			final Existing e = new Existing(Integer.parseInt(m.group(1)), l.find() ? l.group(1).trim() : "(no English label)",
				own != null && own.contains(m.group()));
			final Matcher t = Pattern.compile("<tablePath>(.*?)</tablePath>", Pattern.DOTALL).matcher(m.group(2));
			e.tablePath = t.find() ? t.group(1).trim() : null;
			list.add(e);
		}
		return list;
	}

	private static String ownBlock(final String pText, final int pBinding)
	{
		final int b = pText.indexOf(AssistantXml.begin(pBinding));
		final int e = pText.indexOf(AssistantXml.end(pBinding));
		return b >= 0 && e > b ? pText.substring(b, e + AssistantXml.end(pBinding).length()) : null;
	}

	/**
	 * Merges the binding's function into the file text (null = no file yet). Keeps the id the binding already has in the
	 * file; otherwise takes the next free id.
	 */
	static Merge merge(final String pExisting, final int pBinding, final FunctionDef pFunction, final Map<String, String> pMapping,
		final TargetTable pTable, final String pLlm, final BigDecimal pTemperature)
	{
		final Merge merge = new Merge();
		merge.existing.addAll(AssistantXml.existing(pExisting, pBinding));
		int id = 0;
		int max = 0;
		for (final Existing e : merge.existing)
		{
			max = Math.max(max, e.id);
			if (e.ours)
			{
				id = e.id;
			}
		}
		merge.replaced = id > 0;
		merge.functionId = id > 0 ? id : max + 1;
		final String block = "    " + AssistantXml.begin(pBinding) + "\n"
			+ AssistantXml.element(merge.functionId, pFunction, pMapping, pTable, pLlm, pTemperature) + "    " + AssistantXml.end(pBinding) + "\n";
		if (pExisting == null || pExisting.trim().isEmpty())
		{
			merge.text = "<?xml version='1.0' encoding='UTF-8'?>\n<root>\n" + block + "</root>\n";
			return merge;
		}
		final String own = AssistantXml.ownBlock(pExisting, pBinding);
		if (own != null)
		{
			// replace our block, including the indentation before it and the line break after it
			final int start = pExisting.lastIndexOf('\n', pExisting.indexOf(own)) + 1;
			int stop = pExisting.indexOf(own) + own.length();
			if (stop < pExisting.length() && pExisting.charAt(stop) == '\n')
			{
				stop++;
			}
			merge.text = pExisting.substring(0, start) + block + pExisting.substring(stop);
			return merge;
		}
		final Matcher selfClosed = Pattern.compile("<root\\s*/>").matcher(pExisting);
		if (selfClosed.find())
		{
			merge.text = pExisting.substring(0, selfClosed.start()) + "<root>\n" + block + "</root>" + pExisting.substring(selfClosed.end());
			return merge;
		}
		final int close = pExisting.lastIndexOf("</root>");
		if (close < 0)
		{
			throw new IllegalStateException("The existing file has no <root> element: left untouched.");
		}
		merge.text = pExisting.substring(0, close) + block + pExisting.substring(close);
		return merge;
	}

	/**
	 * The merge used for installs and packages, into a file that may not have this use's markers (a data model assistant
	 * export regenerates the file; a module removed and installed again starts its uses again). Without markers, the function this use was installed as (its id), or else a function on the
	 * same table with the same English label, is taken as this one: it is replaced and keeps its id.
	 */
	static Merge mergeForPackage(final String pExisting, final int pBinding, final Integer pInstalledId, final FunctionDef pFunction,
		final Map<String, String> pMapping, final TargetTable pTable, final String pLlm, final BigDecimal pTemperature)
	{
		String text = pExisting;
		Integer keepId = null;
		if (text != null && AssistantXml.ownBlock(text, pBinding) == null)
		{
			final Matcher m = AssistantXml.FUNCTION.matcher(text);
			while (m.find())
			{
				final Matcher l = AssistantXml.LABEL.matcher(m.group(2));
				final Matcher t = Pattern.compile("<tablePath>(.*?)</tablePath>", Pattern.DOTALL).matcher(m.group(2));
				final boolean sameTable = t.find() && t.group(1).trim().equals(pTable.tablePath);
				// the id the function was installed with, else the same label (the library may have renamed it since)
				final boolean byId = pInstalledId != null && m.group(1).equals(String.valueOf(pInstalledId));
				if (sameTable && (byId || pInstalledId == null && l.find() && Html.unesc(l.group(1).trim()).equals(pFunction.name)))
				{
					keepId = Integer.valueOf(m.group(1));
					final int start = text.lastIndexOf('\n', m.start()) + 1;
					int stop = m.end();
					if (stop < text.length() && text.charAt(stop) == '\n')
					{
						stop++;
					}
					text = text.substring(0, start) + text.substring(stop);
					break;
				}
			}
		}
		final Merge merge = AssistantXml.merge(text, pBinding, pFunction, pMapping, pTable, pLlm, pTemperature);
		if (keepId != null && merge.functionId != keepId.intValue())
		{
			merge.text = merge.text.replaceFirst("(" + Pattern.quote(AssistantXml.begin(pBinding)) + "\\s*<assistanceFunctions>\\s*<id>)\\d+(</id>)", "$1" + keepId + "$2");
			merge.functionId = keepId.intValue();
		}
		merge.adopted = !merge.replaced && keepId != null;
		merge.replaced = merge.replaced || keepId != null;
		return merge;
	}

	/** The text with this binding's block taken out (null when the file holds no block of it). */
	static String remove(final String pExisting, final int pBinding)
	{
		if (pExisting == null)
		{
			return null;
		}
		final String own = AssistantXml.ownBlock(pExisting, pBinding);
		if (own == null)
		{
			return null;
		}
		final int at = pExisting.indexOf(own);
		final int start = pExisting.lastIndexOf('\n', at) + 1;
		int stop = at + own.length();
		if (stop < pExisting.length() && pExisting.charAt(stop) == '\n')
		{
			stop++;
		}
		return pExisting.substring(0, start) + pExisting.substring(stop);
	}

	/** The AI Assistant definition as the data-model MCP tool set_ai_assistant_function expects it (data model assistant models). */
	static com.fasterxml.jackson.databind.node.ObjectNode mcpArguments(final FunctionDef pFunction, final Map<String, String> pMapping, final TargetTable pTable,
		final String pLlm, final BigDecimal pTemperature)
	{
		final Map<String, String> outputNames = AssistantXml.outputNames(pFunction, pMapping, pTable);
		final Map<String, String> virtualIds = AssistantXml.virtualIds(pFunction, outputNames);
		final com.fasterxml.jackson.databind.node.ObjectNode a = AIFunctionsInstaller.MAPPER.createObjectNode();
		a.put("table_path", pTable.tablePath);
		a.putObject("documentation").put("locale", "en-US").put("label", pFunction.name).put("description",
			pFunction.description == null || pFunction.description.isEmpty() ? pFunction.name : pFunction.description);
		final com.fasterxml.jackson.databind.node.ObjectNode c = a.putObject("configuration");
		c.put("enabled", true).put("llm", pLlm).put("prompt", AssistantXml.prompt(pFunction, pMapping, pTable));
		c.put("temperature", pTemperature == null ? "1" : pTemperature.toPlainString());
		final com.fasterxml.jackson.databind.node.ObjectNode f = a.putObject("fields");
		final com.fasterxml.jackson.databind.node.ArrayNode in = f.putArray("input_fields");
		for (final FunctionDef.Slot s : pFunction.inputs())
		{
			if (!AssistantXml.used(s, pMapping))
			{
				continue;
			}
			in.addObject().put("field", pMapping.get(s.slotId)).put("alias", s.alias);
		}
		final com.fasterxml.jackson.databind.node.ArrayNode out = f.putArray("output_fields");
		for (final FunctionDef.Slot s : pFunction.outputs())
		{
			if (!AssistantXml.used(s, pMapping))
			{
				continue;
			}
			out.addObject().put("field", pMapping.get(s.slotId));
		}
		final com.fasterxml.jackson.databind.node.ArrayNode v = f.putArray("virtual_output_fields");
		for (final FunctionDef.Slot s : pFunction.virtualOutputs())
		{
			v.addObject().put("id", virtualIds.get(s.alias)).put("data_type", s.dataType.endsWith("text") ? "text" : "string").put("label", Labels.of(s));
		}
		return a;
	}
}
