package com.on.ebx.aifunctions;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.onwbp.adaptation.Adaptation;
import com.onwbp.adaptation.AdaptationHome;
import com.onwbp.adaptation.AdaptationName;
import com.orchestranetworks.instance.HomeKey;
import com.orchestranetworks.instance.Repository;
import com.orchestranetworks.schema.SchemaNode;
import com.orchestranetworks.service.Session;

/** The choices of the "Use on a table" pickers: dataspaces, then their datasets, then their tables, by label. */
final class TargetPicker
{
	/** One choice: the value posted and the label shown. */
	static final class Choice
	{
		final String value;
		final String label;

		Choice(final String pValue, final String pLabel)
		{
			this.value = pValue;
			this.label = pLabel;
		}
	}

	private TargetPicker()
	{
	}

	/** Open dataspaces the user can read, technical ones and this module's own left out, sorted by label. */
	static List<Choice> dataspaces(final Repository pRepository, final Session pSession)
	{
		final List<Choice> list = new ArrayList<>();
		TargetPicker.walk(pRepository.getReferenceBranch(), pSession, list);
		TargetPicker.disambiguate(list);
		list.sort((a, b) -> a.label.compareToIgnoreCase(b.label));
		return list;
	}

	private static void walk(final AdaptationHome pHome, final Session pSession, final List<Choice> pList)
	{
		if (pHome == null)
		{
			return;
		}
		final String key = pHome.getKey().getName();
		final boolean skip = pHome.isTechnicalBranch() || !pHome.isOpen() || AIFunctionsPaths.DATASPACE.equals(key) || key.startsWith("ebx-")
			|| key.endsWith("-administration") || key.startsWith("ebx_");
		final String label = pHome.getLabelOrName(pSession.getLocale());
		// work dataspaces named by a timestamp (workflows, data model assistant drafts) are not offered unless they have a label
		final boolean work = key.matches("^(DMA_)?\\d{4}-\\d{2}-\\d{2}T.*") && key.equals(label);
		if (!skip && !work && TargetPicker.readable(pSession, pHome))
		{
			pList.add(new Choice(key, label));
		}
		// a child dataspace hangs from a snapshot of its parent (and, in some versions, from the dataspace itself)
		final java.util.Set<AdaptationHome> children = new java.util.LinkedHashSet<>(pHome.getBranchChildren());
		for (final AdaptationHome version : pHome.getVersionChildren())
		{
			children.addAll(version.getBranchChildren());
		}
		for (final AdaptationHome child : children)
		{
			if (child.isBranch())
			{
				TargetPicker.walk(child, pSession, pList);
			}
		}
	}

	private static boolean readable(final Session pSession, final AdaptationHome pHome)
	{
		try
		{
			return !pSession.getPermissions().getHomeAccessPermission(pHome).isHidden();
		}
		catch (final RuntimeException ex)
		{
			return true;
		}
	}

	/** The datasets of a dataspace that have at least one table, by label. */
	static List<Choice> datasets(final Repository pRepository, final Session pSession, final String pDataspace)
	{
		final List<Choice> list = new ArrayList<>();
		final AdaptationHome home = pRepository.lookupHome(HomeKey.forBranchName(pDataspace));
		if (home == null)
		{
			return list;
		}
		final List<Adaptation> all = new ArrayList<>();
		for (final Adaptation root : home.findAllRoots())
		{
			all.add(root);
			all.addAll(home.findAllChildren(root));
		}
		for (final Adaptation ds : all)
		{
			try
			{
				final String name = ds.getAdaptationName().getStringName();
				final com.orchestranetworks.schema.SchemaLocation model = ds.getSchemaLocation();
				final String module = model == null || model.isPublication() ? "" : String.valueOf(model.getModuleName());
				if (name.startsWith("dme_") || name.startsWith("ebx-") || name.endsWith("_MDS") || module.startsWith("ebx-addon-"))
				{
					continue; // technical datasets of EBX and its add-ons
				}
				if (!ds.isSchemaInstance() || TargetPicker.tables(ds, pSession.getLocale()).isEmpty())
				{
					continue;
				}
				if (pSession.getPermissions().getAdaptationAccessPermission(ds).isHidden())
				{
					continue;
				}
				list.add(new Choice(ds.getAdaptationName().getStringName(), ds.getLabelOrName(pSession.getLocale())));
			}
			catch (final RuntimeException ex)
			{
				// a dataset whose model does not load: not offered
			}
		}
		TargetPicker.disambiguate(list);
		list.sort((a, b) -> a.label.compareToIgnoreCase(b.label));
		return list;
	}

	/** The tables of a dataset by label (a table inside a group is shown as "Group › Table"). */
	static List<Choice> tables(final Adaptation pDataset, final Locale pLocale)
	{
		final List<Choice> list = new ArrayList<>();
		TargetPicker.collect(pDataset.getSchemaNode(), "", pLocale, list);
		TargetPicker.disambiguate(list);
		return list;
	}

	static List<Choice> tables(final Repository pRepository, final String pDataspace, final String pDataset, final Locale pLocale)
	{
		final AdaptationHome home = pRepository.lookupHome(HomeKey.forBranchName(pDataspace));
		final Adaptation ds = home == null ? null : home.findAdaptationOrNull(AdaptationName.forName(pDataset));
		return ds == null ? new ArrayList<>() : TargetPicker.tables(ds, pLocale);
	}

	private static void collect(final SchemaNode pNode, final String pPrefix, final Locale pLocale, final List<Choice> pList)
	{
		for (final SchemaNode child : pNode.getNodeChildren())
		{
			final String label = child.getLabel(pLocale);
			final String name = label == null || label.isEmpty() ? child.getPathInSchema().getLastStep().format() : label;
			if ("/root".equals(child.getPathInSchema().format()))
			{
				TargetPicker.collect(child, pPrefix, pLocale, pList);
				continue;
			}
			if (child.isTableNode())
			{
				pList.add(new Choice(child.getPathInSchema().format(), pPrefix + name));
			}
			else if (child.isComplex() && !child.isTerminalValue())
			{
				TargetPicker.collect(child, pPrefix + name + " › ", pLocale, pList);
			}
		}
	}

	/** Adds the technical name to labels that appear more than once. */
	private static void disambiguate(final List<Choice> pList)
	{
		final Map<String, Integer> count = new HashMap<>();
		for (final Choice c : pList)
		{
			count.merge(c.label.toLowerCase(Locale.ROOT), Integer.valueOf(1), Integer::sum);
		}
		for (int i = 0; i < pList.size(); i++)
		{
			final Choice c = pList.get(i);
			if (count.get(c.label.toLowerCase(Locale.ROOT)).intValue() > 1)
			{
				pList.set(i, new Choice(c.value, c.label + " (" + c.value.replaceFirst("^/root/", "") + ")"));
			}
		}
	}

	static String json(final List<Choice> pList)
	{
		final ArrayNode a = AIFunctionsInstaller.MAPPER.createArrayNode();
		for (final Choice c : pList)
		{
			a.addObject().put("v", c.value).put("l", c.label);
		}
		return a.toString();
	}

	/** The label of one choice, or the value when it is not in the list. */
	static String label(final List<Choice> pList, final String pValue)
	{
		for (final Choice c : pList)
		{
			if (c.value.equals(pValue))
			{
				return c.label;
			}
		}
		return pValue;
	}
}
