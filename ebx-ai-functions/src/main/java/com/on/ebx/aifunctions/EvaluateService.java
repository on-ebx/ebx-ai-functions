package com.on.ebx.aifunctions;

import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.onwbp.adaptation.Adaptation;
import com.onwbp.adaptation.AdaptationTable;
import com.onwbp.adaptation.Request;
import com.onwbp.adaptation.RequestResult;
import com.orchestranetworks.service.LoggingCategory;
import com.orchestranetworks.ui.selection.RecordEntitySelection;
import com.orchestranetworks.userservice.UserService;
import com.orchestranetworks.userservice.UserServiceAjaxContext;
import com.orchestranetworks.userservice.UserServiceAjaxResponse;
import com.orchestranetworks.userservice.UserServiceDisplayConfigurator;
import com.orchestranetworks.userservice.UserServiceEventContext;
import com.orchestranetworks.userservice.UserServiceEventOutcome;
import com.orchestranetworks.userservice.UserServiceObjectContextBuilder;
import com.orchestranetworks.userservice.UserServicePaneWriter;
import com.orchestranetworks.userservice.UserServiceProcessEventOutcomeContext;
import com.orchestranetworks.userservice.UserServiceSetupDisplayContext;
import com.orchestranetworks.userservice.UserServiceSetupObjectContext;
import com.orchestranetworks.userservice.UserServiceValidateContext;

/**
 * "Test the function", on a function of the library: runs its test cases on an AI model in the background, shows the
 * progress, then the results of each test in plain words. Any earlier run can be opened from the list. The API key is
 * never shown or logged.
 */
final class EvaluateService implements UserService<RecordEntitySelection>
{
	private Adaptation function;
	private Integer selectedRun;
	private String error;

	@Override
	public void setupObjectContext(final UserServiceSetupObjectContext<RecordEntitySelection> pContext, final UserServiceObjectContextBuilder pBuilder)
	{
		if (pContext.isInitialDisplay())
		{
			this.function = pContext.getEntitySelection().getRecord();
		}
	}

	@Override
	public void setupDisplay(final UserServiceSetupDisplayContext<RecordEntitySelection> pContext, final UserServiceDisplayConfigurator pConfigurator)
	{
		final Adaptation library = this.function.getContainer();
		final Evaluator.Settings settings = new Evaluator.Settings(library);
		final String code = this.function.getString(AIFunctionsPaths.field("code"));
		pConfigurator.setTitle("Test “" + this.function.getString(AIFunctionsPaths.field("name")) + "”");
		pConfigurator.setDetectionOfLostModificationDisabled(true);
		pConfigurator.setContent((com.orchestranetworks.userservice.UserServicePane) (pPane, pWriter) -> this.write(pWriter, library, code, settings));
		final List<com.orchestranetworks.ui.UIButtonSpec> buttons = new ArrayList<>();
		if (settings.keyFile().isFile())
		{
			int i = 0;
			for (final String m : EvaluateService.models(pContext.getRepository(), settings))
			{
				buttons.add(Html.look(pConfigurator.newSubmitButton("Test with " + Labels.model(m), pEvent -> this.run(pEvent, library, code, m)), i == 0,
					"test" + i++));
			}
		}
		pConfigurator.setLeftButtons(buttons.toArray(new com.orchestranetworks.ui.UIButtonSpec[0]));
		pConfigurator.setRightButtons(pConfigurator.newCloseButton());
	}

	/** The models offered: those of the AI Assistant administration, else the default test model and GPT-5. */
	static List<String> models(final com.orchestranetworks.instance.Repository pRepository, final Evaluator.Settings pSettings)
	{
		final List<String> models = new ArrayList<>();
		for (final Labels.Llm l : Labels.llms(pRepository))
		{
			if (l.model != null && !l.model.isEmpty() && !models.contains(l.model))
			{
				models.add(l.model);
			}
		}
		if (models.isEmpty())
		{
			models.add(pSettings.model);
			if (!models.contains("gpt-5"))
			{
				models.add("gpt-5");
			}
		}
		// fastest first
		models.sort((a, b) -> Integer.compare(EvaluateService.speed(a), EvaluateService.speed(b)));
		return models;
	}

	private static int speed(final String pModel)
	{
		return pModel.endsWith("-mini") || pModel.endsWith("-nano") ? 0 : pModel.startsWith("gpt-4") ? 1 : 2;
	}

	private UserServiceEventOutcome run(final UserServiceEventContext pContext, final Adaptation pLibrary, final String pCode, final String pModel)
	{
		this.error = null;
		try
		{
			this.selectedRun = Integer.valueOf(Evaluator.start(pLibrary, pCode, pModel, pContext.getSession().getUserReference().getUserId(),
				LoggingCategory.getKernel()));
		}
		catch (final Exception ex)
		{
			this.error = ex.getMessage() == null ? ex.toString() : ex.getMessage();
		}
		return null;
	}

	private void write(final UserServicePaneWriter pWriter, final Adaptation pLibrary, final String pCode, final Evaluator.Settings pSettings)
	{
		final FunctionDef fn = FunctionDef.of(this.function);
		final int cases = Evaluator.testCases(pLibrary, pCode).size();
		final boolean keyReady = pSettings.keyFile().isFile();
		final StringBuilder h = new StringBuilder(Html.STYLE).append("<div class='aif'>");
		h.append("<p class='lead'>").append(Html.esc(fn.description)).append("</p>");
		h.append("<div class='card'><div style='display:flex;gap:24px;flex-wrap:wrap;align-items:center'>")
			.append("<div><b>").append(cases).append(" test").append(cases == 1 ? "" : "s").append("</b> <span class='muted'>are run with example values; each answer of the AI is checked against what we expect.</span></div>")
			.append("<div>Connection to the AI: ")
			.append(keyReady ? Html.chip("ok", "Ready") : Html.chip("ko", "Not set up")).append("</div></div>");
		if (!keyReady)
		{
			h.append("<p class='small muted' style='margin:8px 0 0'>Testing needs an OpenAI key. Ask your EBX administrator to place the file "
				+ "<b>openai-license.txt</b> in the EBX home folder (or set its location in Settings).</p>");
		}
		h.append("</div>");
		if (this.error != null)
		{
			h.append(Html.banner("ko", Html.esc(this.error)));
		}
		final String url = pWriter.getURLForAjaxRequest(this::ajax);
		final Integer run = this.selectedRun != null ? this.selectedRun : EvaluateService.latestRun(pLibrary, pCode);
		h.append("<div id='aif_sec'>").append(this.section(pLibrary, pCode, run, Locale.ENGLISH)).append("</div></div>");
		pWriter.add(h.toString());
		pWriter.addJS(Html.JS);
		pWriter.addJS("window.aifUrl=" + Html.js(url) + ";"
			+ "window.aifShow=async function(run){var s=document.getElementById('aif_sec');s.innerHTML=await aifAjax(aifUrl,{op:'section',run:run});aifWatch();};"
			+ "window.aifWatch=function(){var r=document.querySelector('#aif_sec [data-running]');if(!r||window.aifTimer)return;var run=r.getAttribute('data-running');"
			+ "window.aifLabels={RUNNING:['run','Running…'],PASSED:['ok','Passed'],FAILED:['ko','Failed'],ERROR:['ko','No answer']};"
			+ "window.aifTimer=setInterval(async function(){var p=JSON.parse(await aifAjax(aifUrl,{op:'poll',run:run}));if(p.status==='DONE'){clearInterval(window.aifTimer);window.aifTimer=null;aifShow(run);return;}"
			+ "var d=+p.done,n=+p.total;var b=document.getElementById('aif_bar');if(b)b.style.width=(n?Math.max(6,Math.round(100*d/n)):6)+'%';"
			+ "var l=document.getElementById('aif_prog');if(l)l.textContent=d+' of '+n+' tests done';"
			+ "document.querySelectorAll('#aif_sec [data-case]').forEach(function(e){var st=(p.cases||{})[e.getAttribute('data-case')];var c=e.querySelector('.chip');"
			+ "if(st&&aifLabels[st]&&c){c.className='chip '+aifLabels[st][0];c.textContent=aifLabels[st][1];e.className='tc'+(st==='RUNNING'?' running':st==='PASSED'?'':' fail');}});"
			+ "},1200);};aifWatch();");
	}

	private void ajax(final UserServiceAjaxContext pContext, final UserServiceAjaxResponse pResponse)
	{
		final Adaptation library = this.function.getContainer();
		final String code = this.function.getString(AIFunctionsPaths.field("code"));
		Integer run = null;
		try
		{
			run = Integer.valueOf(pContext.getParameter("run"));
		}
		catch (final RuntimeException ex)
		{
			// no run
		}
		if ("poll".equals(pContext.getParameter("op")) && run != null)
		{
			final Adaptation r = EvaluateService.runRecord(library, run.intValue());
			if (r == null || !"RUNNING".equals(r.getString(AIFunctionsPaths.field("status"))))
			{
				pResponse.getWriter().add("{\"status\":\"DONE\"}");
				return;
			}
			final java.util.concurrent.atomic.AtomicInteger done = Evaluator.PROGRESS.get(run);
			final com.fasterxml.jackson.databind.node.ObjectNode o = AIFunctionsInstaller.MAPPER.createObjectNode();
			o.put("status", "RUNNING").put("done", done == null ? 0 : done.get()).put("total", EvaluateService.str(r.get(AIFunctionsPaths.field("cases"))));
			final com.fasterxml.jackson.databind.node.ObjectNode cases = o.putObject("cases");
			final Map<String, String> states = Evaluator.CASES.get(run);
			if (states != null)
			{
				states.forEach(cases::put);
			}
			pResponse.getWriter().add(o.toString());
			return;
		}
		this.selectedRun = run;
		pResponse.getWriter().add(this.section(library, code, run, Locale.ENGLISH));
	}

	private static Adaptation runRecord(final Adaptation pLibrary, final int pRun)
	{
		final AdaptationTable runs = pLibrary.getTable(AIFunctionsPaths.EVALUATION_RUN);
		return runs.lookupAdaptationByPrimaryKey(runs.computePrimaryKey(new Object[] { Integer.valueOf(pRun) }));
	}

	private static List<Adaptation> runs(final Adaptation pLibrary, final String pCode)
	{
		final Request request = pLibrary.getTable(AIFunctionsPaths.EVALUATION_RUN).createRequest();
		request.setXPathFilter("./function='" + pCode.replace("'", "''") + "'");
		final RequestResult runs = request.execute();
		final List<Adaptation> list = new ArrayList<>();
		try
		{
			for (Adaptation r; (r = runs.nextAdaptation()) != null;)
			{
				list.add(r);
			}
		}
		finally
		{
			runs.close();
		}
		list.sort((a, b) -> Integer.compare((Integer) b.get(AIFunctionsPaths.field("id")), (Integer) a.get(AIFunctionsPaths.field("id"))));
		return list;
	}

	static Integer latestRun(final Adaptation pLibrary, final String pCode)
	{
		final List<Adaptation> list = EvaluateService.runs(pLibrary, pCode);
		return list.isEmpty() ? null : (Integer) list.get(0).get(AIFunctionsPaths.field("id"));
	}

	/** The runs list and the selected run's results. */
	private String section(final Adaptation pLibrary, final String pCode, final Integer pRun, final Locale pLocale)
	{
		final List<Adaptation> list = EvaluateService.runs(pLibrary, pCode);
		final StringBuilder h = new StringBuilder();
		if (list.isEmpty())
		{
			h.append("<div class='card muted'>No test run yet. Choose an AI model at the bottom of the screen to run the tests.</div>");
			return h.toString();
		}
		final SimpleDateFormat f = new SimpleDateFormat("MMM d, yyyy 'at' h:mm a", Locale.ENGLISH);
		final Integer selected = pRun != null ? pRun : (Integer) list.get(0).get(AIFunctionsPaths.field("id"));
		h.append("<div class='grid2' style='grid-template-columns:minmax(300px,.8fr) 1.6fr;align-items:start'>");
		h.append("<div class='card' style='padding:8px 8px'><h3 style='margin:4px 6px 8px'>Test runs</h3><table class='t'>");
		for (final Adaptation r : list.subList(0, Math.min(15, list.size())))
		{
			final Integer id = (Integer) r.get(AIFunctionsPaths.field("id"));
			final Object started = r.get(AIFunctionsPaths.field("startedAt"));
			h.append("<tr class='click").append(id.equals(selected) ? " sel" : "").append("' onclick='aifShow(").append(id).append(")'><td><b>")
				.append(Html.esc(Labels.model(r.getString(AIFunctionsPaths.field("model"))))).append("</b><br><span class='small muted'>")
				.append(started instanceof Date ? f.format((Date) started) : "").append("</span></td><td style='text-align:right'>")
				.append(EvaluateService.resultChip(r)).append("</td></tr>");
		}
		h.append("</table></div><div>");
		final Adaptation run = EvaluateService.runRecord(pLibrary, selected.intValue());
		if (run != null)
		{
			h.append(this.runDetail(pLibrary, run, pLocale));
		}
		h.append("</div></div>");
		return h.toString();
	}

	private static String resultChip(final Adaptation pRun)
	{
		final String status = pRun.getString(AIFunctionsPaths.field("status"));
		if ("RUNNING".equals(status))
		{
			return Html.chip("run", "Running");
		}
		if (!"COMPLETED".equals(status))
		{
			return Html.chip("ko", "Did not finish");
		}
		final Object passed = pRun.get(AIFunctionsPaths.field("passed"));
		final Object cases = pRun.get(AIFunctionsPaths.field("cases"));
		final boolean all = passed != null && passed.equals(cases);
		return Html.chip(all ? "ok" : "ko", EvaluateService.str(passed) + " of " + EvaluateService.str(cases) + " passed");
	}

	private String runDetail(final Adaptation pLibrary, final Adaptation pRun, final Locale pLocale)
	{
		final StringBuilder h = new StringBuilder();
		final String status = pRun.getString(AIFunctionsPaths.field("status"));
		final String model = Labels.model(pRun.getString(AIFunctionsPaths.field("model")));
		final Integer id = (Integer) pRun.get(AIFunctionsPaths.field("id"));
		if ("RUNNING".equals(status))
		{
			final java.util.concurrent.atomic.AtomicInteger done = Evaluator.PROGRESS.get(id);
			final int d = done == null ? 0 : done.get();
			final Object n = pRun.get(AIFunctionsPaths.field("cases"));
			h.append("<div class='card' data-running='").append(id).append("'><h3 style='margin-top:0'>Testing with ").append(Html.esc(model))
				.append("…</h3><div class='bar'><div id='aif_bar' style='width:6%'></div></div><div id='aif_prog' class='muted'>").append(d)
				.append(" of ").append(EvaluateService.str(n)).append(" tests done</div><p class='small muted' style='margin-bottom:0'>")
				.append("Each test sends example values to the AI and checks its answer. Up to four tests run at the same time; ")
				.append("the full results appear here when the last one finishes.</p></div>");
			final Map<String, String> states = Evaluator.CASES.get(id);
			final Map<String, String> labels = new LinkedHashMap<>();
			for (final FunctionDef.Slot s : FunctionDef.of(this.function).slots)
			{
				labels.put(s.alias, Labels.of(s));
			}
			for (final Adaptation tc : Evaluator.testCases(pLibrary, this.function.getString(AIFunctionsPaths.field("code"))))
			{
				final String tcId = tc.getString(AIFunctionsPaths.field("id"));
				final String st = states == null ? null : states.get(tcId);
				final String title = tc.getString(AIFunctionsPaths.field("description")) != null ? tc.getString(AIFunctionsPaths.field("description")) : tcId;
				h.append("<div class='tc").append("RUNNING".equals(st) ? " running" : st == null || "PASSED".equals(st) ? "" : " fail").append("' data-case='")
					.append(Html.esc(tcId)).append("'><div class='head'><b>").append(Html.esc(title)).append("</b>")
					.append(st == null ? Html.chip("", "Waiting") : "RUNNING".equals(st) ? Html.chip("run", "Running…")
						: "PASSED".equals(st) ? Html.chip("ok", "Passed") : Html.chip("ko", "FAILED".equals(st) ? "Failed" : "No answer"))
					.append("</div><dl class='kv'>");
				EvaluateService.pairs(h, tc.getString(AIFunctionsPaths.field("inputs")), labels, "");
				h.append("</dl></div>");
			}
			return h.toString();
		}
		final String message = pRun.getString(AIFunctionsPaths.field("message"));
		final Object passed = pRun.get(AIFunctionsPaths.field("passed"));
		final Object cases = pRun.get(AIFunctionsPaths.field("cases"));
		final Object latency = pRun.get(AIFunctionsPaths.field("avgLatencyMs"));
		final Object tokens = pRun.get(AIFunctionsPaths.field("totalTokens"));
		final boolean all = passed != null && passed.equals(cases);
		final String stats = "Tested with " + Html.esc(model)
			+ (latency instanceof Integer ? " · about " + String.format(Locale.ENGLISH, "%.0f", ((Integer) latency).intValue() / 1000.0) + " s per test" : "")
			+ (tokens instanceof Integer && ((Integer) tokens).intValue() > 0 ? " · " + NumberFormat.getIntegerInstance(Locale.ENGLISH).format(tokens) + " tokens used" : "");
		if (!"COMPLETED".equals(status))
		{
			h.append(Html.banner("ko", "<b>The run did not finish.</b> " + Html.esc(message == null ? "" : message) + "<div class='small'>" + stats + "</div>"));
		}
		else if (all)
		{
			h.append(Html.banner("ok", "<b>All " + EvaluateService.str(cases) + " tests passed.</b><div class='small'>" + stats + "</div>"));
		}
		else
		{
			h.append(Html.banner("warn", "<b>" + EvaluateService.str(passed) + " of " + EvaluateService.str(cases) + " tests passed.</b> "
				+ "The failed tests below show what was expected and what the AI answered.<div class='small'>" + stats + "</div>"));
		}
		final FunctionDef fn = FunctionDef.of(this.function);
		final Map<String, String> labels = new LinkedHashMap<>();
		for (final FunctionDef.Slot s : fn.slots)
		{
			labels.put(s.alias, Labels.of(s));
		}
		final List<Adaptation> results = new ArrayList<>();
		final RequestResult rr = pLibrary.getTable(AIFunctionsPaths.EVALUATION_RESULT).createRequestResult("./run='" + id + "'");
		try
		{
			for (Adaptation r; (r = rr.nextAdaptation()) != null;)
			{
				results.add(r);
			}
		}
		finally
		{
			rr.close();
		}
		// failed tests first
		results.sort((a, b) -> Boolean.compare(Boolean.TRUE.equals(a.get(AIFunctionsPaths.field("passed"))), Boolean.TRUE.equals(b.get(AIFunctionsPaths.field("passed")))));
		final AdaptationTable testCases = pLibrary.getTable(AIFunctionsPaths.TEST_CASE);
		for (final Adaptation r : results)
		{
			final boolean ok = Boolean.TRUE.equals(r.get(AIFunctionsPaths.field("passed")));
			final String tcId = r.getString(AIFunctionsPaths.field("testCase"));
			final Adaptation tc = testCases.lookupAdaptationByPrimaryKey(testCases.computePrimaryKey(new Object[] { tcId }));
			final String title = tc != null && tc.getString(AIFunctionsPaths.field("description")) != null ? tc.getString(AIFunctionsPaths.field("description")) : tcId;
			h.append("<div class='tc").append(ok ? "" : " fail").append("'><div class='head'><b>").append(Html.esc(title)).append("</b>")
				.append(ok ? Html.chip("ok", "Passed") : Html.chip("ko", "Failed")).append("</div>");
			if (tc != null)
			{
				h.append("<dl class='kv'>");
				EvaluateService.pairs(h, tc.getString(AIFunctionsPaths.field("inputs")), labels, "");
				h.append("</dl>");
			}
			final String err = r.getString(AIFunctionsPaths.field("error"));
			if (err != null && !err.isEmpty())
			{
				h.append("<p class='ko small' style='margin:6px 0 0'>The AI could not answer: ").append(Html.esc(err)).append("</p></div>");
				continue;
			}
			h.append(EvaluateService.checks(r.getString(AIFunctionsPaths.field("checks")), labels));
			final String actual = r.getString(AIFunctionsPaths.field("actual"));
			if (actual != null && !actual.isEmpty())
			{
				h.append("<details><summary class='small'>Full answer of the AI</summary><dl class='kv'>");
				EvaluateService.pairs(h, actual, labels, "");
				h.append("</dl></details>");
			}
			h.append("</div>");
		}
		return h.toString();
	}

	/** Writes the fields of a JSON object as label / value pairs. */
	private static void pairs(final StringBuilder h, final String pJson, final Map<String, String> pLabels, final String pPrefix)
	{
		try
		{
			final JsonNode node = AIFunctionsInstaller.MAPPER.readTree(pJson);
			final Iterator<Map.Entry<String, JsonNode>> it = node.fields();
			while (it.hasNext())
			{
				final Map.Entry<String, JsonNode> e = it.next();
				final String label = pLabels.getOrDefault(e.getKey(), Labels.humanize(e.getKey()));
				final String value = e.getValue().isValueNode() ? e.getValue().asText() : e.getValue().toString();
				h.append("<dt>").append(Html.esc(pPrefix.isEmpty() ? label : pPrefix + label.toLowerCase(Locale.ENGLISH))).append("</dt><dd>")
					.append(value.isEmpty() ? "<span class='muted'>(empty)</span>" : Html.esc(value)).append("</dd>");
			}
		}
		catch (final Exception ex)
		{
			h.append("<dt>Value</dt><dd>").append(Html.esc(pJson)).append("</dd>");
		}
	}

	/** The checks of a result as a list of plain sentences (JSON from 0.5; the text lines of earlier runs are read too). */
	private static String checks(final String pChecks, final Map<String, String> pLabels)
	{
		final StringBuilder h = new StringBuilder("<ul class='checks'>");
		if (pChecks == null)
		{
			return "";
		}
		try
		{
			final List<String[]> items = new ArrayList<>();
			if (pChecks.trim().startsWith("["))
			{
				for (final JsonNode c : AIFunctionsInstaller.MAPPER.readTree(pChecks))
				{
					items.add(new String[] { c.path("field").asText(), c.path("rule").asText(), c.path("value").asText(""), c.path("passed").asBoolean() ? "1" : "0",
						c.path("got").asText(""), c.path("why").asText("") });
				}
			}
			else
			{
				final java.util.regex.Pattern line = java.util.regex.Pattern.compile("^(PASS|FAIL) (\\S+) (\\S+)(?: \"(.*)\")? -> \"(.*)\"$");
				for (final String l : pChecks.split("\\R"))
				{
					final java.util.regex.Matcher m = line.matcher(l.trim());
					if (m.matches())
					{
						items.add(new String[] { m.group(2), m.group(3), m.group(4) == null ? "" : m.group(4), "PASS".equals(m.group(1)) ? "1" : "0", m.group(5), "" });
					}
				}
			}
			for (final String[] c : items)
			{
				final boolean ok = "1".equals(c[3]);
				final String field = pLabels.getOrDefault(c[0], Labels.humanize(c[0]));
				final String rule = Labels.expectation(field, c[1], c[2]);
				h.append("<li>").append(ok ? "<span class='ok'>✓</span> " : "<span class='ko'>✗</span> ")
					.append(Html.esc(c[5].isEmpty() ? rule : c[5])).append(c[5].isEmpty() ? "" : " <span class='small muted'>(checked: the answer " + Html.esc(rule.substring(field.length()).trim()) + ")</span>");
				if (!ok)
				{
					h.append("<span class='got'>The AI answered: ").append(c[4].isEmpty() ? "(nothing)" : "“" + Html.esc(c[4]) + "”").append("</span>");
				}
				h.append("</li>");
			}
		}
		catch (final Exception ex)
		{
			h.append("<li>").append(Html.esc(pChecks)).append("</li>");
		}
		return h.append("</ul>").toString();
	}

	private static String str(final Object pValue)
	{
		return pValue == null ? "" : String.valueOf(pValue);
	}

	@Override
	public void validate(final UserServiceValidateContext<RecordEntitySelection> pContext)
	{
	}

	@Override
	public UserServiceEventOutcome processEventOutcome(final UserServiceProcessEventOutcomeContext<RecordEntitySelection> pContext,
		final UserServiceEventOutcome pOutcome)
	{
		return pOutcome;
	}
}
