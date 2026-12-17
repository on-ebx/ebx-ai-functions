package com.on.ebx.aifunctions;

import java.io.File;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Date;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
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
 * Runs the test cases of a function against an OpenAI-compatible chat completions endpoint and records an EvaluationRun
 * with one EvaluationResult per test case.
 * <p>
 * The request mirrors what the AI Assistant does: the function's prompt with its ${alias} placeholders filled from the
 * test case, and an instruction to answer with a JSON object whose keys are the outputs (real and virtual). Scores are
 * therefore close to, not identical with, what the AI Assistant would produce in the UI.
 * <p>
 * The API key is read from a file on the server at each run and is never stored, displayed or logged.
 */
final class Evaluator
{
	static final int PARALLEL = 4;
	/** Test cases finished so far, per running run id (for the progress bar of the Test screen). */
	static final java.util.concurrent.ConcurrentHashMap<Integer, java.util.concurrent.atomic.AtomicInteger> PROGRESS = new java.util.concurrent.ConcurrentHashMap<>();
	/** State of each test of a running run: RUNNING, PASSED, FAILED or ERROR (absent = waiting). */
	static final java.util.concurrent.ConcurrentHashMap<Integer, java.util.Map<String, String>> CASES = new java.util.concurrent.ConcurrentHashMap<>();
	private static final ExecutorService RUNS = Executors.newSingleThreadExecutor(r -> {
		final Thread t = new Thread(r, "ai-functions-evaluation");
		t.setDaemon(true);
		return t;
	});
	private static volatile Session systemSession;

	private Evaluator()
	{
	}

	static void install(final Session pSystemSession)
	{
		Evaluator.systemSession = pSystemSession;
	}

	/** The module's system session (counts kept up to date by the library), else the given one. */
	static Session systemSessionOr(final Session pSession)
	{
		final Session s = Evaluator.systemSession;
		return s == null ? pSession : s;
	}

	static void shutdown()
	{
		Evaluator.RUNS.shutdownNow();
		Evaluator.systemSession = null;
	}

	/** Settings of the library dataset. */
	static final class Settings
	{
		final String keyFilePath;
		final String baseUrl;
		final String model;
		final int timeoutSeconds;

		Settings(final Adaptation pLibrary)
		{
			this.keyFilePath = pLibrary.getString(com.orchestranetworks.schema.Path.parse("/root/Settings/keyFilePath"));
			final String url = pLibrary.getString(com.orchestranetworks.schema.Path.parse("/root/Settings/baseUrl"));
			this.baseUrl = url == null || url.isEmpty() ? "https://api.openai.com/v1" : url.replaceAll("/+$", "");
			final String m = pLibrary.getString(com.orchestranetworks.schema.Path.parse("/root/Settings/evaluationModel"));
			this.model = Labels.current(m == null || m.isEmpty() ? Labels.DEFAULT_TEST_MODEL : m);
			final Object t = pLibrary.get(com.orchestranetworks.schema.Path.parse("/root/Settings/timeoutSeconds"));
			this.timeoutSeconds = t instanceof Integer ? ((Integer) t).intValue() : 120;
		}

		/** The key file used: the setting, else <EBX home>/openai-license.txt, else <EBX home>/ai-functions/openai.key. */
		File keyFile()
		{
			if (this.keyFilePath != null && !this.keyFilePath.trim().isEmpty())
			{
				return new File(this.keyFilePath.trim());
			}
			final String home = System.getProperty("ebx.home", "");
			final File license = new File(home, "openai-license.txt");
			return license.isFile() ? license : new File(new File(home, "ai-functions"), "openai.key");
		}
	}

	/** Reads the key: an sk-... token anywhere in the file, else the value of a KEY=value line, else the first line. */
	static String readKey(final File pFile) throws Exception
	{
		if (!pFile.isFile())
		{
			throw new IllegalStateException("API key file not found: " + pFile.getAbsolutePath() + " (Settings, API key file).");
		}
		final String text = new String(Files.readAllBytes(pFile.toPath()), StandardCharsets.UTF_8);
		final Matcher sk = Pattern.compile("sk-[A-Za-z0-9_\\-]{20,}").matcher(text);
		if (sk.find())
		{
			return sk.group();
		}
		for (final String line : text.split("\\R"))
		{
			final String l = line.trim();
			if (l.isEmpty() || l.startsWith("#"))
			{
				continue;
			}
			final int eq = l.indexOf('=');
			return (eq > 0 ? l.substring(eq + 1) : l).trim().replaceAll("^[\"']|[\"']$", "");
		}
		throw new IllegalStateException("The API key file " + pFile.getName() + " is empty.");
	}

	/** Starts a run in the background; returns the id of the EvaluationRun record (status RUNNING). */
	static int start(final Adaptation pLibrary, final String pFunctionCode, final String pModel, final String pStartedBy, final LoggingCategory pLog)
		throws Exception
	{
		final Session session = Evaluator.systemSession;
		if (session == null)
		{
			throw new IllegalStateException("The evaluation runner is not started (repository startup of ebx-ai-functions did not run).");
		}
		final Settings settings = new Settings(pLibrary);
		final String model = pModel == null || pModel.isEmpty() ? settings.model : pModel;
		final String key = Evaluator.readKey(settings.keyFile()); // fails now, in the user's page, when the file is missing
		final FunctionDef function = FunctionDef.of(FunctionDef.functionRecord(pLibrary, pFunctionCode));
		final List<Adaptation> cases = Evaluator.testCases(pLibrary, pFunctionCode);
		if (cases.isEmpty())
		{
			throw new IllegalStateException("Function " + pFunctionCode + " has no enabled test case.");
		}
		final int runId = Evaluator.createRun(pLibrary, session, pFunctionCode, model, cases.size(), pStartedBy);
		Evaluator.PROGRESS.put(Integer.valueOf(runId), new java.util.concurrent.atomic.AtomicInteger());
		Evaluator.CASES.put(Integer.valueOf(runId), new java.util.concurrent.ConcurrentHashMap<>());
		Evaluator.RUNS.submit(() -> Evaluator.run(pLibrary, session, function, cases, runId, model, key, settings, pLog));
		return runId;
	}

	/** Runs the function once on values typed in by the user ("Try it"): nothing is recorded. */
	static Outcome tryOnce(final Adaptation pLibrary, final String pFunctionCode, final String pModel, final String pInputs) throws Exception
	{
		final Settings settings = new Settings(pLibrary);
		final String model = pModel == null || pModel.isEmpty() ? settings.model : pModel;
		final String key = Evaluator.readKey(settings.keyFile());
		final FunctionDef function = FunctionDef.of(FunctionDef.functionRecord(pLibrary, pFunctionCode));
		final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).build();
		return Evaluator.runCase(client, function, "try", pInputs, "{}", model, key, settings);
	}

	static List<Adaptation> testCases(final Adaptation pLibrary, final String pCode)
	{
		final List<Adaptation> list = new ArrayList<>();
		final RequestResult r = pLibrary.getTable(AIFunctionsPaths.TEST_CASE)
			.createRequestResult("./function='" + pCode.replace("'", "''") + "'");
		try
		{
			for (Adaptation a; (a = r.nextAdaptation()) != null;)
			{
				if (!Boolean.FALSE.equals(a.get(AIFunctionsPaths.field("enabled"))))
				{
					list.add(a);
				}
			}
		}
		finally
		{
			r.close();
		}
		return list;
	}

	private static int createRun(final Adaptation pLibrary, final Session pSession, final String pCode, final String pModel, final int pCases,
		final String pBy) throws Exception
	{
		final int[] id = { 0 };
		final ProcedureResult result = ProgrammaticService.createForSession(pSession, pLibrary.getHome()).execute(new Procedure()
		{
			@Override
			public void execute(final ProcedureContext pContext) throws Exception
			{
				pContext.setAllPrivileges(true);
				final AdaptationTable runs = pLibrary.getTable(AIFunctionsPaths.EVALUATION_RUN);
				final ValueContextForUpdate v = pContext.getContextForNewOccurrence(runs);
				v.setValue(pCode, AIFunctionsPaths.field("function"));
				v.setValue(pModel, AIFunctionsPaths.field("model"));
				v.setValue("RUNNING", AIFunctionsPaths.field("status"));
				v.setValue(new Date(), AIFunctionsPaths.field("startedAt"));
				v.setValue(Integer.valueOf(pCases), AIFunctionsPaths.field("cases"));
				v.setValue(pBy, AIFunctionsPaths.field("startedBy"));
				final Adaptation created = pContext.doCreateOccurrence(v, runs);
				id[0] = ((Integer) created.get(AIFunctionsPaths.field("id"))).intValue();
			}
		});
		if (result.hasFailed())
		{
			throw new IllegalStateException(result.getExceptionFullMessage(Locale.ENGLISH));
		}
		return id[0];
	}

	/** One test case's outcome. */
	static final class Outcome
	{
		String testCase;
		boolean passed;
		BigDecimal score;
		String actual;
		String checks;
		int latencyMs;
		int tokens;
		String error;
	}

	private static void run(final Adaptation pLibrary, final Session pSession, final FunctionDef pFunction, final List<Adaptation> pCases, final int pRunId,
		final String pModel, final String pKey, final Settings pSettings, final LoggingCategory pLog)
	{
		final List<Outcome> outcomes = new ArrayList<>();
		String message = null;
		final ExecutorService pool = Executors.newFixedThreadPool(Evaluator.PARALLEL);
		try
		{
			final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).build();
			final List<Future<Outcome>> futures = new ArrayList<>();
			for (final Adaptation tc : pCases)
			{
				final String id = tc.getString(AIFunctionsPaths.field("id"));
				final String inputs = tc.getString(AIFunctionsPaths.field("inputs"));
				final String expected = tc.getString(AIFunctionsPaths.field("expected"));
				futures.add(pool.submit(() -> {
					final java.util.Map<String, String> states = Evaluator.CASES.get(Integer.valueOf(pRunId));
					if (states != null)
					{
						states.put(id, "RUNNING");
					}
					Outcome o = null;
					try
					{
						o = Evaluator.runCase(client, pFunction, id, inputs, expected, pModel, pKey, pSettings);
						return o;
					}
					finally
					{
						if (states != null)
						{
							states.put(id, o == null || o.error != null ? "ERROR" : o.passed ? "PASSED" : "FAILED");
						}
						final java.util.concurrent.atomic.AtomicInteger done = Evaluator.PROGRESS.get(Integer.valueOf(pRunId));
						if (done != null)
						{
							done.incrementAndGet();
						}
					}
				}));
			}
			for (final Future<Outcome> f : futures)
			{
				outcomes.add(f.get());
			}
		}
		catch (final Exception ex)
		{
			message = "Run interrupted: " + ex;
		}
		finally
		{
			pool.shutdownNow();
		}
		Evaluator.record(pLibrary, pSession, pRunId, outcomes, message, pLog);
		Evaluator.PROGRESS.remove(Integer.valueOf(pRunId));
		Evaluator.CASES.remove(Integer.valueOf(pRunId));
	}

	static Outcome runCase(final HttpClient pClient, final FunctionDef pFunction, final String pTestCase, final String pInputs, final String pExpected,
		final String pModel, final String pKey, final Settings pSettings)
	{
		final Outcome o = new Outcome();
		o.testCase = pTestCase;
		final long start = System.currentTimeMillis();
		try
		{
			final JsonNode inputs = AIFunctionsInstaller.MAPPER.readTree(pInputs == null ? "{}" : pInputs);
			final String prompt = Evaluator.prompt(pFunction, inputs);
			final List<String> keys = new ArrayList<>();
			for (final FunctionDef.Slot s : pFunction.slots)
			{
				if (s.isOutput() || s.isVirtualOutput())
				{
					keys.add(s.alias);
				}
			}
			final ObjectNode body = AIFunctionsInstaller.MAPPER.createObjectNode();
			body.put("model", pModel);
			final ArrayNode messages = body.putArray("messages");
			messages.addObject().put("role", "system").put("content",
				"You assist a data steward editing a master data record. Answer only with a JSON object whose keys are exactly: " + String.join(", ", keys)
					+ ". Use an empty string for a value you leave empty.");
			messages.addObject().put("role", "user").put("content", prompt);
			body.putObject("response_format").put("type", "json_object");
			final HttpRequest request = HttpRequest.newBuilder(URI.create(pSettings.baseUrl + "/chat/completions"))
				.timeout(Duration.ofSeconds(pSettings.timeoutSeconds)).header("Content-Type", "application/json").header("Authorization", "Bearer " + pKey)
				.POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8)).build();
			final HttpResponse<String> response = pClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
			o.latencyMs = (int) (System.currentTimeMillis() - start);
			if (response.statusCode() / 100 != 2)
			{
				final JsonNode err = AIFunctionsInstaller.MAPPER.readTree(response.body());
				throw new IllegalStateException("HTTP " + response.statusCode() + ": " + err.path("error").path("message").asText(response.body()));
			}
			final JsonNode json = AIFunctionsInstaller.MAPPER.readTree(response.body());
			o.tokens = json.path("usage").path("total_tokens").asInt(0);
			final String content = json.path("choices").path(0).path("message").path("content").asText("{}");
			final JsonNode actual = AIFunctionsInstaller.MAPPER.readTree(content);
			o.actual = AIFunctionsInstaller.MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(actual);
			Evaluator.score(o, actual, AIFunctionsInstaller.MAPPER.readTree(pExpected == null ? "{}" : pExpected));
		}
		catch (final Exception ex)
		{
			o.latencyMs = (int) (System.currentTimeMillis() - start);
			o.passed = false;
			o.score = BigDecimal.ZERO;
			o.error = ex.getMessage() == null ? ex.toString() : ex.getMessage();
		}
		return o;
	}

	/**
	 * The instructions for a test or a try: an optional input with no value is left out (as on a table that has no such
	 * field), settings take the test's value or their default, the other inputs are replaced by their value.
	 */
	static String prompt(final FunctionDef pFunction, final JsonNode pInputs)
	{
		final java.util.Set<String> absent = new java.util.LinkedHashSet<>();
		final java.util.Map<String, String> settings = new java.util.LinkedHashMap<>();
		for (final FunctionDef.Slot s : pFunction.slots)
		{
			final String v = pInputs.path(s.alias).isValueNode() ? pInputs.path(s.alias).asText("") : "";
			if (s.isInput() && !s.required && v.trim().isEmpty())
			{
				absent.add(s.alias);
			}
			else if (s.isSetting())
			{
				settings.put(s.alias, v.trim().isEmpty() ? (s.defaultValue == null ? "" : s.defaultValue) : v.trim());
			}
		}
		String prompt = AssistantXml.fill(pFunction.prompt, pFunction, absent, java.util.Collections.emptySet(), settings);
		for (final FunctionDef.Slot in : pFunction.inputs())
		{
			prompt = prompt.replace("${" + in.alias + "}", pInputs.path(in.alias).asText(""));
		}
		return prompt;
	}

	/** Applies each expected rule to the answer; the case passes when every check passes. */
	static void score(final Outcome pOutcome, final JsonNode pActual, final JsonNode pExpected)
	{
		final com.fasterxml.jackson.databind.node.ArrayNode checks = AIFunctionsInstaller.MAPPER.createArrayNode();
		int total = 0;
		int ok = 0;
		final Iterator<Map.Entry<String, JsonNode>> it = pExpected.fields();
		while (it.hasNext())
		{
			final Map.Entry<String, JsonNode> e = it.next();
			final String rule = e.getValue().path("rule").asText("EXACT");
			final String want = e.getValue().path("value").asText("");
			final String got = pActual.path(e.getKey()).isMissingNode() || pActual.path(e.getKey()).isNull() ? "" : pActual.path(e.getKey()).asText("");
			final boolean pass = Evaluator.check(rule, want, got);
			total++;
			if (pass)
			{
				ok++;
			}
			checks.addObject().put("field", e.getKey()).put("rule", rule).put("value", want).put("why", e.getValue().path("why").asText("")).put("passed", pass)
				.put("got", got.length() > 400 ? got.substring(0, 397) + "..." : got);
		}
		pOutcome.passed = total > 0 && ok == total;
		pOutcome.score = total == 0 ? BigDecimal.ZERO : BigDecimal.valueOf(ok).divide(BigDecimal.valueOf(total), 2, RoundingMode.HALF_UP);
		pOutcome.checks = checks.toString();
	}

	static boolean check(final String pRule, final String pWant, final String pGot)
	{
		final String got = pGot == null ? "" : pGot.trim();
		switch (pRule)
		{
		case "EXACT":
			return got.equals(pWant.trim());
		case "NORMALIZED":
			return Evaluator.normalize(got).equals(Evaluator.normalize(pWant));
		case "CONTAINS":
			return got.toLowerCase(Locale.ROOT).contains(pWant.toLowerCase(Locale.ROOT));
		case "REGEX":
			return Pattern.compile(pWant).matcher(got).find();
		case "REGEX_OR_EMPTY":
			return got.isEmpty() || Pattern.compile(pWant).matcher(got).find();
		case "NON_EMPTY":
			return !got.isEmpty();
		case "EMPTY":
			return got.isEmpty();
		default:
			return false;
		}
	}

	private static String normalize(final String pText)
	{
		return pText == null ? "" : pText.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
	}

	private static void record(final Adaptation pLibrary, final Session pSession, final int pRunId, final List<Outcome> pOutcomes, final String pMessage,
		final LoggingCategory pLog)
	{
		final ProcedureResult result = ProgrammaticService.createForSession(pSession, pLibrary.getHome()).execute(new Procedure()
		{
			@Override
			public void execute(final ProcedureContext pContext) throws Exception
			{
				pContext.setAllPrivileges(true);
				final AdaptationTable results = pLibrary.getTable(AIFunctionsPaths.EVALUATION_RESULT);
				int passed = 0;
				long latency = 0;
				int tokens = 0;
				for (final Outcome o : pOutcomes)
				{
					final ValueContextForUpdate v = pContext.getContextForNewOccurrence(results);
					v.setValue(String.valueOf(pRunId), AIFunctionsPaths.field("run"));
					v.setValue(o.testCase, AIFunctionsPaths.field("testCase"));
					v.setValue(Boolean.valueOf(o.passed), AIFunctionsPaths.field("passed"));
					v.setValue(o.score, AIFunctionsPaths.field("score"));
					v.setValue(o.actual, AIFunctionsPaths.field("actual"));
					v.setValue(o.checks, AIFunctionsPaths.field("checks"));
					v.setValue(Integer.valueOf(o.latencyMs), AIFunctionsPaths.field("latencyMs"));
					v.setValue(o.error, AIFunctionsPaths.field("error"));
					pContext.doCreateOccurrence(v, results);
					passed += o.passed ? 1 : 0;
					latency += o.latencyMs;
					tokens += o.tokens;
				}
				final AdaptationTable runs = pLibrary.getTable(AIFunctionsPaths.EVALUATION_RUN);
				final Adaptation run = runs.lookupAdaptationByPrimaryKey(runs.computePrimaryKey(new Object[] { Integer.valueOf(pRunId) }));
				final ValueContextForUpdate v = pContext.getContext(run.getAdaptationName());
				final int n = pOutcomes.size();
				v.setValue(pMessage == null ? "COMPLETED" : "FAILED", AIFunctionsPaths.field("status"));
				v.setValue(new Date(), AIFunctionsPaths.field("finishedAt"));
				v.setValue(Integer.valueOf(passed), AIFunctionsPaths.field("passed"));
				v.setValue(n == 0 ? BigDecimal.ZERO : BigDecimal.valueOf(passed * 100L).divide(BigDecimal.valueOf(n), 1, RoundingMode.HALF_UP),
					AIFunctionsPaths.field("passRate"));
				v.setValue(Integer.valueOf(n == 0 ? 0 : (int) (latency / n)), AIFunctionsPaths.field("avgLatencyMs"));
				v.setValue(Integer.valueOf(tokens), AIFunctionsPaths.field("totalTokens"));
				v.setValue(pMessage, AIFunctionsPaths.field("message"));
				pContext.doModifyContent(run, v);
			}
		});
		if (result.hasFailed())
		{
			pLog.error("[ai-functions] evaluation run " + pRunId + " could not be recorded: " + result.getExceptionFullMessage(Locale.ENGLISH));
		}
		else
		{
			pLog.info("[ai-functions] evaluation run " + pRunId + " recorded (" + pOutcomes.size() + " case(s))");
		}
		Stats.refresh(pLibrary, pSession, pLog);
	}
}
