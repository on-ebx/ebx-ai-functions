package com.on.ebx.aifunctions;

import java.math.BigDecimal;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

import com.onwbp.adaptation.Adaptation;
import com.onwbp.adaptation.AdaptationTable;
import com.onwbp.adaptation.RequestResult;
import com.orchestranetworks.service.LoggingCategory;
import com.orchestranetworks.service.Procedure;
import com.orchestranetworks.service.ProcedureContext;
import com.orchestranetworks.service.ProcedureResult;
import com.orchestranetworks.service.ProgrammaticService;
import com.orchestranetworks.service.Session;
import com.orchestranetworks.service.ValueContextForUpdate;

/**
 * Keeps on each function the figures the AI functions explorer and the table view show: number of tests, of test runs,
 * best pass rate, last test, tables it is used on, and tables where it is active. Stored rather than computed by the
 * explorer, so that the page needs no SQL over the linked tables and stays fast. Refreshed after each change that moves
 * them (seed, test run, use on a table, install, remove).
 */
final class Stats
{
	private static final class Figures
	{
		int tests;
		int runs;
		BigDecimal best;
		Date last;
		int tables;
		int active;
	}

	private Stats()
	{
	}

	static void refresh(final Adaptation pLibrary, final Session pSession, final LoggingCategory pLog)
	{
		if (pLibrary == null)
		{
			return;
		}
		try
		{
			final Map<String, Figures> byFunction = new HashMap<>();
			Stats.each(pLibrary.getTable(AIFunctionsPaths.TEST_CASE), r -> Stats.of(byFunction, r).tests++);
			Stats.each(pLibrary.getTable(AIFunctionsPaths.EVALUATION_RUN), r -> {
				final Figures f = Stats.of(byFunction, r);
				f.runs++;
				final BigDecimal rate = (BigDecimal) r.get(AIFunctionsPaths.field("passRate"));
				if (rate != null && (f.best == null || rate.compareTo(f.best) > 0))
				{
					f.best = rate;
				}
				final Date at = (Date) r.get(AIFunctionsPaths.field("startedAt"));
				if (at != null && (f.last == null || at.after(f.last)))
				{
					f.last = at;
				}
			});
			Stats.each(pLibrary.getTable(AIFunctionsPaths.BINDING), r -> {
				final Figures f = Stats.of(byFunction, r);
				final String status = r.getString(AIFunctionsPaths.field("status"));
				if (!"REMOVED".equals(status))
				{
					f.tables++;
				}
				if ("INSTALLED".equals(status))
				{
					f.active++;
				}
			});
			final ProcedureResult result = ProgrammaticService.createForSession(pSession, pLibrary.getHome()).execute(new Procedure()
			{
				@Override
				public void execute(final ProcedureContext pContext) throws Exception
				{
					pContext.setAllPrivileges(true);
					final AdaptationTable functions = pLibrary.getTable(AIFunctionsPaths.FUNCTION);
					final java.util.List<Adaptation> rows = new java.util.ArrayList<>();
					Stats.each(functions, rows::add);
					for (final Adaptation fn : rows)
					{
						final Figures f = byFunction.getOrDefault(fn.getString(AIFunctionsPaths.field("code")), new Figures());
						final String group = Stats.group(fn.getString(AIFunctionsPaths.field("category")));
						if (Stats.same(fn, f) && java.util.Objects.equals(group, fn.getString(AIFunctionsPaths.field("displayGroup"))))
						{
							continue;
						}
						final ValueContextForUpdate v = pContext.getContext(fn.getAdaptationName());
						v.setValue(group, AIFunctionsPaths.field("displayGroup"));
						v.setValue(Integer.valueOf(f.tests), AIFunctionsPaths.field("testsCount"));
						v.setValue(Integer.valueOf(f.runs), AIFunctionsPaths.field("runsCount"));
						v.setValue(f.best, AIFunctionsPaths.field("bestPassRate"));
						v.setValue(f.last, AIFunctionsPaths.field("lastTestedAt"));
						v.setValue(Integer.valueOf(f.tables), AIFunctionsPaths.field("tablesCount"));
						v.setValue(Integer.valueOf(f.active), AIFunctionsPaths.field("activeCount"));
						pContext.doModifyContent(fn, v);
					}
				}
			});
			if (result.hasFailed() && pLog != null)
			{
				pLog.warn("[ai-functions] figures not refreshed: " + result.getExceptionFullMessage(Locale.ENGLISH));
			}
		}
		catch (final RuntimeException ex)
		{
			if (pLog != null)
			{
				pLog.warn("[ai-functions] figures not refreshed: " + ex);
			}
		}
	}

	private static final java.util.List<String> ORDER = java.util.Arrays.asList("STANDARDIZATION", "VALIDATION", "ENRICHMENT", "CLASSIFICATION",
		"EXTRACTION", "GENERATION", "TRANSLATION", "QUALITY", "MATCHING");

	/** Explorer group of a category: Standardize first, then Validate, Enrich, Classify, Extract, Write, Translate, Data quality, Match. */
	static String group(final String pCategory)
	{
		final int i = Stats.ORDER.indexOf(pCategory);
		return i < 0 ? null : String.format("%02d", Integer.valueOf(i + 1));
	}

	private static boolean same(final Adaptation pFn, final Figures pF)
	{
		return Objects.equals(pFn.get(AIFunctionsPaths.field("testsCount")), Integer.valueOf(pF.tests))
			&& Objects.equals(pFn.get(AIFunctionsPaths.field("runsCount")), Integer.valueOf(pF.runs))
			&& Stats.sameDecimal((BigDecimal) pFn.get(AIFunctionsPaths.field("bestPassRate")), pF.best)
			&& Objects.equals(pFn.get(AIFunctionsPaths.field("lastTestedAt")), pF.last)
			&& Objects.equals(pFn.get(AIFunctionsPaths.field("tablesCount")), Integer.valueOf(pF.tables))
			&& Objects.equals(pFn.get(AIFunctionsPaths.field("activeCount")), Integer.valueOf(pF.active));
	}

	private static boolean sameDecimal(final BigDecimal pA, final BigDecimal pB)
	{
		return pA == null ? pB == null : pB != null && pA.compareTo(pB) == 0;
	}

	private static Figures of(final Map<String, Figures> pMap, final Adaptation pRow)
	{
		final Object code = pRow.get(AIFunctionsPaths.field("function"));
		return pMap.computeIfAbsent(code == null ? "" : String.valueOf(code), k -> new Figures());
	}

	private static void each(final AdaptationTable pTable, final java.util.function.Consumer<Adaptation> pDo)
	{
		final RequestResult r = pTable.createRequestResult(null);
		try
		{
			for (Adaptation a; (a = r.nextAdaptation()) != null;)
			{
				pDo.accept(a);
			}
		}
		finally
		{
			r.close();
		}
	}
}
