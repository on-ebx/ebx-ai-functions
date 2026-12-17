package com.on.ebx.aifunctions;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.onwbp.adaptation.Adaptation;
import com.onwbp.adaptation.AdaptationHome;
import com.onwbp.adaptation.AdaptationName;
import com.onwbp.adaptation.AdaptationTable;
import com.onwbp.adaptation.RequestResult;
import com.orchestranetworks.instance.HomeKey;
import com.orchestranetworks.instance.Repository;

/** A function of the library with its slots, read from the AIFunctionLibrary dataset. */
final class FunctionDef
{
	/** An input, output or virtual slot of a function. */
	static final class Slot
	{
		final String slotId;
		final String role;
		final String alias;
		final String label;
		final String dataType;
		final int order;
		/** Inputs and outputs: false when the function also works without it (a table may have no such field). */
		final boolean required;
		/** Settings (VIRTUAL_INPUT): the value used when the table's own choice is empty. */
		final String defaultValue;

		Slot(final Adaptation pRecord)
		{
			this.slotId = pRecord.getString(AIFunctionsPaths.field("slotId"));
			this.role = pRecord.getString(AIFunctionsPaths.field("role"));
			this.alias = pRecord.getString(AIFunctionsPaths.field("alias"));
			this.label = pRecord.getString(AIFunctionsPaths.field("label"));
			final String type = pRecord.getString(AIFunctionsPaths.field("dataType"));
			this.dataType = type == null ? "xs:string" : type;
			final Object o = pRecord.get(AIFunctionsPaths.field("order"));
			this.order = o instanceof Integer ? ((Integer) o).intValue() : 999;
			this.required = !"OPTIONAL".equals(Slot.value(pRecord, "need"));
			final Object d = Slot.value(pRecord, "defaultValue");
			this.defaultValue = d == null ? null : d.toString();
		}

		/** A field of the slot, or null when the library's model is older than this module (no such field yet). */
		private static Object value(final Adaptation pRecord, final String pField)
		{
			return pRecord.getContainerTable().getTableOccurrenceRootNode().getNode(AIFunctionsPaths.field(pField)) == null ? null : pRecord.get(AIFunctionsPaths.field(pField));
		}

		/** A setting of the function, chosen once per table (for example the target language), not read from the record. */
		boolean isSetting()
		{
			return "VIRTUAL_INPUT".equals(this.role);
		}

		/** Key of a setting's value in the field mapping of a table. */
		String mappingKey()
		{
			return this.slotId;
		}

		boolean isInput()
		{
			return "INPUT".equals(this.role);
		}

		boolean isOutput()
		{
			return "OUTPUT".equals(this.role);
		}

		boolean isVirtualOutput()
		{
			return "VIRTUAL_OUTPUT".equals(this.role);
		}

		/** Inputs and outputs are mapped to fields of the target table; virtual slots are not. */
		boolean isMapped()
		{
			return this.isInput() || this.isOutput();
		}
	}

	final Adaptation record;
	final String code;
	final String name;
	final String description;
	final String prompt;
	final List<Slot> slots = new ArrayList<>();

	private FunctionDef(final Adaptation pFunction)
	{
		this.record = pFunction;
		this.code = pFunction.getString(AIFunctionsPaths.field("code"));
		this.name = pFunction.getString(AIFunctionsPaths.field("name"));
		this.description = pFunction.getString(AIFunctionsPaths.field("description"));
		this.prompt = pFunction.getString(AIFunctionsPaths.field("prompt"));
		final AdaptationTable slots = pFunction.getContainer().getTable(AIFunctionsPaths.SLOT);
		final RequestResult result = slots.createRequestResult("./function='" + this.code.replace("'", "''") + "'");
		try
		{
			for (Adaptation slot; (slot = result.nextAdaptation()) != null;)
			{
				this.slots.add(new Slot(slot));
			}
		}
		finally
		{
			result.close();
		}
		this.slots.sort(Comparator.comparingInt((final Slot s) -> s.order));
	}

	static FunctionDef of(final Adaptation pFunction)
	{
		return new FunctionDef(pFunction);
	}

	List<Slot> inputs()
	{
		final List<Slot> list = new ArrayList<>();
		for (final Slot s : this.slots)
		{
			if (s.isInput())
			{
				list.add(s);
			}
		}
		return list;
	}

	List<Slot> outputs()
	{
		final List<Slot> list = new ArrayList<>();
		for (final Slot s : this.slots)
		{
			if (s.isOutput())
			{
				list.add(s);
			}
		}
		return list;
	}

	List<Slot> virtualOutputs()
	{
		final List<Slot> list = new ArrayList<>();
		for (final Slot s : this.slots)
		{
			if (s.isVirtualOutput())
			{
				list.add(s);
			}
		}
		return list;
	}

	/** Settings chosen per table (VIRTUAL_INPUT slots). */
	List<Slot> settings()
	{
		final List<Slot> list = new ArrayList<>();
		for (final Slot s : this.slots)
		{
			if (s.isSetting())
			{
				list.add(s);
			}
		}
		return list;
	}

	/** The library dataset, or null when the module is not installed. */
	static Adaptation library(final Repository pRepository)
	{
		final AdaptationHome home = pRepository.lookupHome(HomeKey.forBranchName(AIFunctionsPaths.DATASPACE));
		return home == null ? null : home.findAdaptationOrNull(AdaptationName.forName(AIFunctionsPaths.LIBRARY_DATASET));
	}

	static Adaptation functionRecord(final Adaptation pLibrary, final String pCode)
	{
		final AdaptationTable table = pLibrary.getTable(AIFunctionsPaths.FUNCTION);
		return table.lookupAdaptationByPrimaryKey(table.computePrimaryKey(new Object[] { pCode }));
	}
}
