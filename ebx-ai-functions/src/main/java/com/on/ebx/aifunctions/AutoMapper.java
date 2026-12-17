package com.on.ebx.aifunctions;

import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Suggests, for each input and output slot of a function, the field of a target table it should read or write: same name
 * first, then known synonyms, then a label containing the slot name. Text slots prefer text fields; foreign keys are only
 * proposed when nothing else matches (the AI Assistant warns that they expose referenced data). Pure: nothing is written.
 */
final class AutoMapper
{
	private static final Map<String, List<String>> SYNONYMS = new HashMap<>();
	static
	{
		AutoMapper.syn("name", "name", "companyname", "organizationname", "label", "fullname", "productname", "displayname");
		AutoMapper.syn("street", "street", "streetaddress", "addressline1", "address1", "line1", "address", "streetname");
		AutoMapper.syn("addressline1", "addressline1", "address1", "line1", "street", "streetaddress", "address", "streetname", "addressline");
		AutoMapper.syn("addressline2", "addressline2", "address2", "line2", "street2", "addresscomplement", "complement", "additionaladdress");
		AutoMapper.syn("addressline3", "addressline3", "address3", "line3", "street3");
		AutoMapper.syn("country", "country", "countrycode", "countryname", "addresscountry", "countryinput", "countryofsale", "market");
		AutoMapper.syn("middlename", "middlename", "middlenames", "secondname", "middleinitial");
		AutoMapper.syn("suffix", "suffix", "namesuffix", "generationalsuffix");
		AutoMapper.syn("nacelabel", "nacelabel", "naceactivity", "nacedescription", "nace");
		AutoMapper.syn("streetnumber", "streetnumber", "number", "housenumber", "streetno", "buildingnumber", "numero", "civicnumber");
		AutoMapper.syn("city", "city", "town", "locality", "cityname");
		AutoMapper.syn("postalcode", "postalcode", "zip", "zipcode", "postcode", "cp");
		AutoMapper.syn("stateregion", "state", "region", "province", "stateprovince", "stateregion", "county");
		AutoMapper.syn("addresscountry", "country", "countrycode", "countryname", "addresscountry");
		AutoMapper.syn("countryinput", "country", "countryname", "countrytext", "countryinput");
		AutoMapper.syn("countrycode", "countrycode", "isocode", "iso2", "countryisocode", "iso");
		AutoMapper.syn("countrylabel", "countryname", "countrylabel", "country");
		AutoMapper.syn("email", "email", "mail", "emailaddress", "courriel");
		AutoMapper.syn("phone", "phone", "telephone", "phonenumber", "tel", "mobile", "mobilephone", "workphone");
		AutoMapper.syn("description", "description", "desc", "longdescription", "businessdescription");
		AutoMapper.syn("legalentityidentifier", "legalentityidentifier", "lei", "leicode");
		AutoMapper.syn("activitysector", "activitysector", "sector", "industry", "naics", "businesssector");
		AutoMapper.syn("legalname", "legalname", "registeredname", "officialname", "companylegalname");
		AutoMapper.syn("rawdescription", "rawdescription", "supplierdescription", "shortdescription", "sourcedescription", "description");
		AutoMapper.syn("marketingdescription", "marketingdescription", "longdescription", "webdescription", "description");
		AutoMapper.syn("targetlocale", "targetlocale", "locale", "language", "targetlanguage");
		AutoMapper.syn("translateddescription", "translateddescription", "localizeddescription", "descriptiontranslated");
		AutoMapper.syn("gs1brickcode", "gs1brickcode", "gpcbrickcode", "brickcode", "gpccode");
		AutoMapper.syn("gs1bricklabel", "gs1bricklabel", "gpcbrick", "bricklabel", "gpclabel");
		AutoMapper.syn("unspsccode", "unspsccode", "unspsc");
		AutoMapper.syn("unspsclabel", "unspsclabel", "unspsccommodity", "unspscdescription");
	}

	private AutoMapper()
	{
	}

	private static void syn(final String pSlot, final String... pNames)
	{
		AutoMapper.SYNONYMS.put(pSlot, Arrays.asList(pNames));
	}

	static String norm(final String pText)
	{
		return pText == null ? "" : pText.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
	}

	/** slotId -> absolute field path ("" when nothing fits). Inputs and outputs only. */
	static Map<String, String> map(final FunctionDef pFunction, final TargetTable pTable)
	{
		final Map<String, String> mapping = new LinkedHashMap<>();
		for (final FunctionDef.Slot slot : pFunction.slots)
		{
			if (!slot.isMapped())
			{
				continue;
			}
			final TargetTable.Field field = AutoMapper.best(slot, pTable);
			mapping.put(slot.slotId, field == null ? "" : field.path);
		}
		return mapping;
	}

	private static TargetTable.Field best(final FunctionDef.Slot pSlot, final TargetTable pTable)
	{
		final String key = AutoMapper.norm(pSlot.alias);
		final List<String> synonyms = AutoMapper.SYNONYMS.getOrDefault(key, Arrays.asList(key));
		TargetTable.Field bestField = null;
		int bestScore = 0;
		for (final TargetTable.Field f : pTable.fields.values())
		{
			final String name = AutoMapper.norm(f.name);
			int score = 0;
			if (name.equals(key))
			{
				score = 100;
			}
			else
			{
				final int index = synonyms.indexOf(name);
				if (index >= 0)
				{
					score = 80 - index;
				}
				else if (key.length() > 3 && AutoMapper.norm(f.label).contains(key))
				{
					score = 40;
				}
			}
			if (score == 0)
			{
				continue;
			}
			if (f.foreignKey)
			{
				score -= 30;
			}
			if (!f.type.endsWith(":string") && !f.type.endsWith(":text") && !f.type.endsWith(":email") && !f.type.endsWith(":name"))
			{
				score -= 20;
			}
			if (score > bestScore)
			{
				bestScore = score;
				bestField = f;
			}
		}
		// an optional input or output is left out rather than matched on a loose guess (label containing the name)
		return bestScore > (pSlot.required ? 0 : 50) ? bestField : null;
	}
}
