package com.on.ebx.aifunctions;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.onwbp.adaptation.Adaptation;
import com.onwbp.adaptation.AdaptationHome;
import com.onwbp.adaptation.AdaptationName;
import com.onwbp.adaptation.AdaptationTable;
import com.orchestranetworks.instance.HomeKey;
import com.orchestranetworks.instance.Repository;
import com.orchestranetworks.schema.Path;
import com.orchestranetworks.schema.SchemaLocation;
import com.orchestranetworks.schema.SchemaNode;
import com.orchestranetworks.schema.SchemaTypeName;

/**
 * A table of a customer's dataset that a function is put on: its fields (terminal values, groups flattened), the kind of
 * data model it belongs to, and, for a module model, the AI Assistant file next to the XSD. Read-only.
 */
final class TargetTable
{
	/** A terminal field of the table. */
	static final class Field
	{
		/** Absolute path as the AI Assistant expects it, for example /root/Companies/Identification/Name. */
		final String path;
		/** Path below the record, for example Identification/Name. */
		final String relative;
		final String name;
		final String label;
		final String type;
		final Integer maxLength;
		final boolean foreignKey;

		Field(final String pPath, final String pRelative, final String pName, final String pLabel, final String pType, final Integer pMaxLength,
			final boolean pForeignKey)
		{
			this.path = pPath;
			this.relative = pRelative;
			this.name = pName;
			this.label = pLabel;
			this.type = pType;
			this.maxLength = pMaxLength;
			this.foreignKey = pForeignKey;
		}
	}

	final Adaptation dataset;
	final String tablePath;
	final SchemaLocation schema;
	final Map<String, Field> fields = new LinkedHashMap<>();

	private TargetTable(final Adaptation pDataset, final String pTablePath, final Locale pLocale)
	{
		this.dataset = pDataset;
		this.tablePath = pTablePath;
		this.schema = pDataset.getSchemaLocation();
		final AdaptationTable table = pDataset.getTable(Path.parse(pTablePath));
		this.collect(table.getTableOccurrenceRootNode(), pLocale);
	}

	/** Resolves a dataspace, dataset and table; throws with a readable message when one is missing. */
	static TargetTable resolve(final Repository pRepository, final String pDataspace, final String pDataset, final String pTablePath, final Locale pLocale)
	{
		final AdaptationHome home = pRepository.lookupHome(HomeKey.forBranchName(pDataspace));
		if (home == null)
		{
			throw new IllegalArgumentException("Dataspace '" + pDataspace + "' not found (use its key, for example Companies).");
		}
		final Adaptation dataset = home.findAdaptationOrNull(AdaptationName.forName(pDataset));
		if (dataset == null)
		{
			throw new IllegalArgumentException("Dataset '" + pDataset + "' not found in dataspace '" + pDataspace + "'.");
		}
		final SchemaNode node = dataset.getSchemaNode().getNode(Path.parse(pTablePath));
		if (node == null || !node.isTableNode())
		{
			throw new IllegalArgumentException("'" + pTablePath + "' is not a table of dataset " + pDataset + ". Tables: " + TargetTable.tables(dataset));
		}
		return new TargetTable(dataset, pTablePath, pLocale);
	}

	/** The table paths of a dataset, for pickers and error messages. */
	static List<String> tables(final Adaptation pDataset)
	{
		final List<String> list = new ArrayList<>();
		TargetTable.collectTables(pDataset.getSchemaNode(), list);
		return list;
	}

	private static void collectTables(final SchemaNode pNode, final List<String> pList)
	{
		for (final SchemaNode child : pNode.getNodeChildren())
		{
			if (child.isTableNode())
			{
				pList.add(child.getPathInSchema().format());
			}
			else if (child.isComplex() && !child.isTerminalValue())
			{
				TargetTable.collectTables(child, pList);
			}
		}
	}

	private void collect(final SchemaNode pNode, final Locale pLocale)
	{
		for (final SchemaNode child : pNode.getNodeChildren())
		{
			if (child.isAssociationNode() || child.isValueFunction())
			{
				continue;
			}
			if (child.isTerminalValue())
			{
				final String relative = child.getPathInAdaptation().format().replaceFirst("^\\./", "").replaceFirst("^/", "");
				final SchemaTypeName type = child.getXsTypeName();
				final String typeName = type == null ? "?" : (type.isOSDDatatype() ? "osd:" : "xs:") + type.getNameWithoutPrefix();
				Integer max = null;
				if (child.getFacetMaxLength() != null)
				{
					max = child.getFacetMaxLength().getValue();
				}
				else if (child.getFacetLength() != null)
				{
					max = child.getFacetLength().getValue();
				}
				final String name = relative.contains("/") ? relative.substring(relative.lastIndexOf('/') + 1) : relative;
				this.fields.put(relative, new Field(this.tablePath + "/" + relative, relative, name, child.getLabel(pLocale), typeName, max,
					child.getFacetOnTableReference() != null));
			}
			else if (child.isComplex())
			{
				this.collect(child, pLocale);
			}
		}
	}

	/** DMA = a model of the data model assistant (published); MODULE = an XSD packaged in a module. */
	String modelKind()
	{
		return this.schema.isPublication() ? "DMA" : "MODULE";
	}

	String modelDescription()
	{
		return this.schema.isPublication() ? "Data model assistant model '" + this.schema.getPublicationName() + "'"
			: "Module " + this.schema.getModuleName() + ", " + this.schema.getPathInModule();
	}

	/** For a module model: the XSD file on disk, or null (packaged war, URI...). */
	File xsdFile()
	{
		return this.schema.isPublication() ? null : this.schema.getFileOrNull();
	}

	/** For a module model: the AI Assistant file EBX reads next to the XSD ({@code <Model>_@assistant.xml}), or null. */
	File assistantFile()
	{
		final File xsd = this.xsdFile();
		if (xsd == null)
		{
			return null;
		}
		final String base = xsd.getName().replaceFirst("\\.xsd$", "");
		return new File(xsd.getParentFile(), base + "_@assistant.xml");
	}

	Field byPath(final String pAbsolutePath)
	{
		for (final Field f : this.fields.values())
		{
			if (f.path.equals(pAbsolutePath))
			{
				return f;
			}
		}
		return null;
	}
}
