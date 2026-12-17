package com.on.ebx.aifunctions;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.onwbp.adaptation.Adaptation;
import com.onwbp.adaptation.AdaptationHome;
import com.onwbp.adaptation.AdaptationName;
import com.onwbp.adaptation.AdaptationTable;
import com.onwbp.adaptation.RequestResult;
import com.orchestranetworks.instance.HomeKey;
import com.orchestranetworks.instance.Repository;
import com.orchestranetworks.schema.Path;

/** Business-friendly wording shared by the screens: field names, AI models, test expectations. */
final class Labels
{
	private Labels()
	{
	}

	/** "legalEntityIdentifier" becomes "Legal entity identifier"; "addressCountry" becomes "Address country". */
	static String humanize(final String pName)
	{
		if (pName == null || pName.isEmpty())
		{
			return "";
		}
		switch (pName)
		{
		case "legalEntityIdentifier":
			return "Legal Entity Identifier (LEI)";
		case "rawDescription":
			return "Current description";
		case "marketingDescription":
			return "Improved description";
		case "countryInput":
			return "Country (as entered)";
		case "gs1BrickCode":
			return "GS1 brick code";
		case "gs1BrickLabel":
			return "GS1 brick";
		case "unspscCode":
			return "UNSPSC code";
		case "unspscLabel":
			return "UNSPSC commodity";
		case "isoDate":
			return "Date (ISO)";
		case "taxIdValid":
			return "Tax ID format valid";
		case "ibanValid":
			return "IBAN valid";
		case "naicsCode":
			return "NAICS code";
		case "naceCode":
			return "NACE code";
		case "targetLocale":
			return "Target language";
		default:
			break;
		}
		final String spaced = pName.replaceAll("([a-z0-9])([A-Z])", "$1 $2").replace('_', ' ').toLowerCase(Locale.ENGLISH);
		return Character.toUpperCase(spaced.charAt(0)) + spaced.substring(1);
	}

	/** The label of an input or output of a function: its own label, else its alias in words. */
	static String of(final FunctionDef.Slot pSlot)
	{
		return pSlot.label != null && !pSlot.label.trim().isEmpty() ? pSlot.label : Labels.humanize(pSlot.alias);
	}

	/** The default model of Test the function (OpenAI's fast, efficient model in December 2026). */
	static final String DEFAULT_TEST_MODEL = "gpt-6.1-terra";

	/** OpenAI models shut down on December 11, 2026, and the replacements OpenAI lists for them. */
	private static final java.util.Map<String, String> RETIRED = java.util.Map.of("gpt-5-mini", "gpt-6.1-terra", "gpt-5", "gpt-6.2-sol", "gpt-5-nano",
		"gpt-6-luna");

	/** A model OpenAI no longer serves is replaced by the one OpenAI recommends; other names are kept as they are. */
	static String current(final String pModel)
	{
		return pModel == null ? null : Labels.RETIRED.getOrDefault(pModel.trim(), pModel.trim());
	}

	/** Whether OpenAI no longer serves the model. */
	static boolean retired(final String pModel)
	{
		return pModel != null && Labels.RETIRED.containsKey(pModel.trim());
	}

	/** "gpt-5-mini" becomes "GPT-5 mini", "gpt-6.1-terra" becomes "GPT-6.1 Terra". */
	static String model(final String pModel)
	{
		if (pModel == null || pModel.isEmpty())
		{
			return "";
		}
		final StringBuilder b = new StringBuilder();
		final String[] parts = pModel.replaceFirst("^gpt", "GPT").split("-");
		for (int i = 0; i < parts.length; i++)
		{
			final String p = parts[i];
			if (i == 0)
			{
				b.append(p);
			}
			else if (i == 1 && p.matches("[0-9][0-9.]*[a-z]?"))
			{
				b.append('-').append(p);
			}
			else if (p.equals("mini") || p.equals("nano"))
			{
				b.append(' ').append(p);
			}
			else
			{
				b.append(' ').append(Character.toUpperCase(p.charAt(0))).append(p.substring(1));
			}
		}
		return b.toString();
	}

	/** One line on what a model is good at, for pickers. */
	static String modelHint(final String pModel)
	{
		if (pModel == null)
		{
			return "";
		}
		if (Labels.retired(pModel))
		{
			return "retired by OpenAI: choose another model";
		}
		if (pModel.endsWith("-luna"))
		{
			return "fastest, lowest cost";
		}
		if (pModel.endsWith("-terra") || pModel.endsWith("-mini") || pModel.endsWith("-nano"))
		{
			return "fast, low cost";
		}
		if (pModel.endsWith("-sol"))
		{
			return "thorough";
		}
		if (pModel.endsWith("-astra"))
		{
			return "most capable, slowest";
		}
		if (pModel.startsWith("gpt-5"))
		{
			return "most thorough, slower";
		}
		if (pModel.startsWith("gpt-4o"))
		{
			return "fast";
		}
		return "";
	}

	/** An AI model configured in EBX's AI Assistant administration. */
	static final class Llm
	{
		final String id;
		final String label;
		final String model;

		Llm(final String pId, final String pLabel, final String pModel)
		{
			this.id = pId;
			this.label = pLabel;
			this.model = pModel;
		}

		String display()
		{
			final String m = Labels.model(this.model);
			return m.isEmpty() ? this.label : m;
		}
	}

	/** The AI models of the AI Assistant administration (dataspace assistant-administration), in id order. */
	static List<Llm> llms(final Repository pRepository)
	{
		final List<Llm> list = new ArrayList<>();
		try
		{
			final AdaptationHome home = pRepository.lookupHome(HomeKey.forBranchName("assistant-administration"));
			final Adaptation ds = home == null ? null : home.findAdaptationOrNull(AdaptationName.forName("assistant-administration"));
			final AdaptationTable table = ds == null ? null : ds.getTable(Path.parse("/root/LLMs"));
			if (table == null)
			{
				return list;
			}
			final RequestResult r = table.createRequest().execute();
			try
			{
				for (Adaptation a; (a = r.nextAdaptation()) != null;)
				{
					list.add(new Llm(String.valueOf(a.get(Path.parse("./id"))), a.getString(Path.parse("./label")), Labels.modelOf(a)));
				}
			}
			finally
			{
				r.close();
			}
		}
		catch (final RuntimeException ex)
		{
			// administration not readable or shaped differently: the pickers fall back to plain ids
		}
		list.sort((a, b) -> {
			try
			{
				return Integer.compare(Integer.parseInt(a.id), Integer.parseInt(b.id));
			}
			catch (final NumberFormatException ex)
			{
				return a.id.compareTo(b.id);
			}
		});
		return list;
	}

	/** The model name of an LLM row: its LLM type, or its custom type when the type is "[custom]" (a model EBX does not list). */
	private static String modelOf(final Adaptation pRow)
	{
		final String type = pRow.getString(Path.parse("./LLM_type"));
		if (type != null && type.startsWith("[") && pRow.getSchemaNode().getNode(Path.parse("./LLM_customType")) != null)
		{
			final String custom = pRow.getString(Path.parse("./LLM_customType"));
			return custom == null || custom.trim().isEmpty() ? type : custom.trim();
		}
		return type;
	}

	static Llm llm(final Repository pRepository, final String pId)
	{
		final String id = pId == null || pId.isEmpty() ? "1" : pId;
		for (final Llm l : Labels.llms(pRepository))
		{
			if (l.id.equals(id))
			{
				return l;
			}
		}
		return new Llm(id, "AI model " + id, null);
	}

	/** An expectation of a test case in words: "Description is filled in", "LEI is left empty". */
	static String expectation(final String pField, final String pRule, final String pValue)
	{
		final String v = pValue == null ? "" : pValue;
		switch (pRule == null ? "" : pRule)
		{
		case "EXACT":
			return pField + " is exactly “" + v + "”";
		case "NORMALIZED":
			return pField + " is “" + v + "”";
		case "CONTAINS":
			return pField + " mentions “" + v + "”";
		case "REGEX":
		{
			final String words = Labels.regexInWords(v);
			return words != null ? pField + " " + words : pField + " has the expected format" + Labels.formatHint(v);
		}
		case "REGEX_OR_EMPTY":
		{
			final String words = Labels.regexInWords(v);
			return pField + " is left empty or " + (words != null ? words : "has the expected format" + Labels.formatHint(v));
		}
		case "NON_EMPTY":
			return pField + " is filled in";
		case "EMPTY":
			return pField + " is left empty (no guessing)";
		default:
			return pField + " " + pRule + " " + v;
		}
	}

	/** The simple regular expressions of the pack in words; null when the expression is not one of them. */
	private static String regexInWords(final String pRegex)
	{
		final java.util.regex.Matcher words = java.util.regex.Pattern.compile("^\\(\\?i\\)\\(?([^()\\[\\]{}*+?^$\\\\]+)\\)?$").matcher(pRegex);
		if (words.matches())
		{
			final String[] options = words.group(1).split("\\|");
			final StringBuilder b = new StringBuilder("mentions ");
			for (int i = 0; i < options.length; i++)
			{
				b.append(i == 0 ? "" : i == options.length - 1 ? " or " : ", ").append('“').append(options[i].trim()).append('”');
			}
			return b.toString();
		}
		final java.util.regex.Matcher digits = java.util.regex.Pattern.compile("^\\^([0-9]?)\\[0-9\\]\\{(\\d+)\\}\\$$").matcher(pRegex);
		if (digits.matches())
		{
			final int n = Integer.parseInt(digits.group(2)) + digits.group(1).length();
			return "is a " + n + "-digit code" + (digits.group(1).isEmpty() ? "" : " starting with " + digits.group(1));
		}
		if ("^(?![0-9]).*".equals(pRegex))
		{
			return "does not start with a number";
		}
		return null;
	}

	/** A short explanation for the regular expressions the pack uses. */
	private static String formatHint(final String pRegex)
	{
		if (pRegex.contains("{18}[0-9]{2}"))
		{
			return " (20 characters)";
		}
		if (pRegex.startsWith("^\\+") || pRegex.contains("\\+[1-9]"))
		{
			return " (international number, starting with +)";
		}
		if (pRegex.contains("@"))
		{
			return " (an email address)";
		}
		if (pRegex.matches("\\^\\[A-Z\\]\\{2\\}\\$"))
		{
			return " (2-letter country code)";
		}
		return "";
	}
}
