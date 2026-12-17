package com.on.ebx.aifunctions;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.onwbp.adaptation.Adaptation;
import com.orchestranetworks.instance.Repository;
import com.orchestranetworks.service.Session;
import com.orchestranetworks.ui.UIButtonSpec;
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
 * "Use on a table", on a function of the library, in three steps on one screen: choose the table (dataspace, dataset,
 * table and AI model from lists), choose its fields (proposed automatically), then review and install. Nothing outside
 * the library changes before Install.
 */
final class UseOnTableService implements UserService<RecordEntitySelection>, ReviewPanel.Handler
{
	private static final String[] STEPS = { "Choose the table", "Choose the fields", "Review and install" };

	private Adaptation function;
	private int step = 1;
	private String dataspace = "";
	private String dataset = "";
	private String tablePath = "";
	private String llm = "";
	private String tableLabel;
	private TargetTable target;
	private Map<String, String> mapping;
	private Integer assignment;
	private String error;
	private String message;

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
		final FunctionDef fn = FunctionDef.of(this.function);
		pConfigurator.setTitle("Use “" + fn.name + "” on a table");
		pConfigurator.setDetectionOfLostModificationDisabled(true);
		final Repository repository = pContext.getRepository();
		final Session session = pContext.getSession();
		if (this.step == 3)
		{
			final Adaptation record = Assignment.byId(this.function.getContainer(), this.assignment.intValue());
			final Assignment a = Assignment.load(record, repository, session.getLocale());
			pConfigurator.setContent((com.orchestranetworks.userservice.UserServicePane) (pPane, pWriter) -> {
				pWriter.add(Html.STYLE + "<div class='aif'>" + Html.steps(3, UseOnTableService.STEPS) + "</div>");
				ReviewPanel.write(pWriter, a, repository, session, this.message);
			});
			final UIButtonSpec back = Html.look(pConfigurator.newSubmitButton("Back to the fields", pEvent -> {
				this.step = 2;
				this.message = null;
				return null;
			}), false, "back");
			final UIButtonSpec[] hidden = ReviewPanel.hiddenButtons(pConfigurator, this);
			pConfigurator.setLeftButtons(back, hidden[0], hidden[1], hidden[2], hidden[3]);
			pConfigurator.setRightButtons(pConfigurator.newCloseButton());
			return;
		}
		pConfigurator.setContent((com.orchestranetworks.userservice.UserServicePane) (pPane, pWriter) -> this.write(pWriter, fn, repository, session));
		if (this.step == 1)
		{
			pConfigurator.setLeftButtons(Html.look(pConfigurator.newSubmitButton("Next: choose the fields", this::toFields), true, "next"));
		}
		else
		{
			pConfigurator.setLeftButtons(Html.look(pConfigurator.newSubmitButton("Next: review", this::toReview), true, "next"),
				Html.look(pConfigurator.newSubmitButton("Back", pEvent -> {
					this.step = 1;
					this.error = null;
					return null;
				}), false, "back"));
		}
		pConfigurator.setRightButtons(pConfigurator.newCancelButton());
	}

	private void write(final UserServicePaneWriter pWriter, final FunctionDef pFn, final Repository pRepository, final Session pSession)
	{
		final StringBuilder h = new StringBuilder(Html.STYLE).append("<div class='aif'>").append(Html.steps(this.step, UseOnTableService.STEPS));
		h.append("<p class='lead'>").append(Html.esc(pFn.description)).append("</p>");
		if (this.error != null)
		{
			h.append(Html.banner("ko", Html.esc(this.error)));
		}
		else if (this.step < 3 && !Assignment.canUseOnTables(pSession, this.function.getContainer()))
		{
			h.append(Html.banner("info", "<b>You can look, not change.</b> Your EBX profile may read the AI function library but not add functions "
				+ "to tables. You can see which fields the function would use; ask a Data Steward or an administrator to add it."));
		}
		if (this.step == 1)
		{
			this.writeTable(h, pWriter, pFn, pRepository, pSession);
		}
		else
		{
			this.writeFields(h, pFn);
		}
		h.append("</div>");
		pWriter.add(h.toString());
	}

	private void writeTable(final StringBuilder h, final UserServicePaneWriter pWriter, final FunctionDef pFn, final Repository pRepository, final Session pSession)
	{
		final List<TargetPicker.Choice> spaces = TargetPicker.dataspaces(pRepository, pSession);
		h.append("<div class='card'><div class='small'><b>This function reads</b> ");
		for (final FunctionDef.Slot s : pFn.inputs())
		{
			h.append(Html.chip("in", Labels.of(s) + (s.required ? "" : " (optional)")));
		}
		h.append(" <b style='margin-left:10px'>and fills in</b> ");
		for (final FunctionDef.Slot s : pFn.outputs())
		{
			h.append(Html.chip("out", Labels.of(s) + (s.required ? "" : " (optional)")));
		}
		h.append("<div class='muted' style='margin-top:4px'>The function is generic: pick a table that has fields like these; you match them in the next step. "
			+ "Optional ones are used only when your table has such a field.</div></div></div>");
		h.append("<div class='card'><h3 style='margin-top:0'>Which table should get this function?</h3><div class='grid3'>");
		h.append("<div class='field'><label for='aif_ds'>Dataspace</label><select class='in' id='aif_ds' name='aif_ds' onchange='aifSpace()'>")
			.append("<option value=''>Choose a dataspace</option>");
		for (final TargetPicker.Choice c : spaces)
		{
			h.append("<option value='").append(Html.esc(c.value)).append("'").append(c.value.equals(this.dataspace) ? " selected" : "").append(">")
				.append(Html.esc(c.label)).append("</option>");
		}
		h.append("</select></div>");
		h.append("<div class='field'><label for='aif_dset'>Dataset</label><select class='in' id='aif_dset' name='aif_dset' onchange='aifSet()' disabled>")
			.append("<option value=''>Choose a dataspace first</option></select></div>");
		h.append("<div class='field'><label for='aif_table'>Table</label><select class='in' id='aif_table' name='aif_table' disabled>")
			.append("<option value=''>Choose a dataset first</option></select></div>");
		h.append("</div>");
		final List<Labels.Llm> llms = Labels.llms(pRepository);
		final Map<String, String> results = UseOnTableService.bestResults(this.function.getContainer(), pFn.code);
		h.append("<h3>Which AI model should answer?</h3><div class='field' style='max-width:620px'>")
			.append("<select class='in' name='aif_llm' id='aif_llm'>");
		if (llms.isEmpty())
		{
			h.append("<option value=''>The default AI model of the AI Assistant</option>");
		}
		final String preferred = this.llm.isEmpty() ? UseOnTableService.preferred(llms, results) : this.llm;
		for (final Labels.Llm l : llms)
		{
			final String hint = Labels.modelHint(l.model);
			final String tested = l.model == null ? null : results.get(l.model);
			h.append("<option value='").append(Html.esc(l.id)).append("'").append(l.id.equals(preferred) ? " selected" : "").append(">")
				.append(Html.esc(l.display())).append(hint.isEmpty() ? "" : " — " + Html.esc(hint)).append(tested == null ? "" : " — tests: " + Html.esc(tested))
				.append("</option>");
		}
		h.append("</select><span class='small muted'>The models configured in the AI Assistant administration of EBX.")
			.append(results.isEmpty() ? " Test the function first to see how each model does." : "").append("</span></div></div>");
		final String url = pWriter.getURLForAjaxRequest(this::ajax);
		pWriter.addJS(Html.JS);
		pWriter.addJS("window.aifUrl=" + Html.js(url) + ";window.aifPre={dset:" + Html.js(this.dataset) + ",table:" + Html.js(this.tablePath) + "};"
			+ "window.aifFill=function(sel,list,empty,keep){sel.innerHTML='';var o=document.createElement('option');o.value='';o.textContent=list.length?empty:'Nothing to choose here';sel.appendChild(o);"
			+ "list.forEach(function(c){var x=document.createElement('option');x.value=c.v;x.textContent=c.l;if(c.v===keep)x.selected=true;sel.appendChild(x);});sel.disabled=!list.length;};"
			+ "window.aifSpace=async function(){var ds=document.getElementById('aif_ds').value,d=document.getElementById('aif_dset'),t=document.getElementById('aif_table');"
			+ "aifFill(t,[],'Choose a dataset first');t.disabled=true;if(!ds){aifFill(d,[],'Choose a dataspace first');d.disabled=true;return;}"
			+ "d.innerHTML='<option>Loading…</option>';var l=JSON.parse(await aifAjax(aifUrl,{q:'datasets',ds:ds}));aifFill(d,l,'Choose a dataset',aifPre.dset);aifPre.dset='';"
			+ "if(l.length===1){d.value=l[0].v;}if(d.value)aifSet();};"
			+ "window.aifSet=async function(){var ds=document.getElementById('aif_ds').value,dset=document.getElementById('aif_dset').value,t=document.getElementById('aif_table');"
			+ "if(!dset){aifFill(t,[],'Choose a dataset first');t.disabled=true;return;}t.innerHTML='<option>Loading…</option>';"
			+ "var l=JSON.parse(await aifAjax(aifUrl,{q:'tables',ds:ds,dset:dset}));aifFill(t,l,'Choose a table',aifPre.table);aifPre.table='';if(l.length===1)t.value=l[0].v;};"
			+ "if(document.getElementById('aif_ds').value)aifSpace();");
	}

	/** Per model, the result of the latest completed test run of the function ("5 of 5 passed"). */
	private static Map<String, String> bestResults(final Adaptation pLibrary, final String pCode)
	{
		final Map<String, String> map = new LinkedHashMap<>();
		final com.onwbp.adaptation.RequestResult r = pLibrary.getTable(AIFunctionsPaths.EVALUATION_RUN)
			.createRequestResult("./function='" + pCode.replace("'", "''") + "' and ./status='COMPLETED'");
		final Map<String, Integer> latest = new LinkedHashMap<>();
		try
		{
			for (Adaptation a; (a = r.nextAdaptation()) != null;)
			{
				final String model = a.getString(AIFunctionsPaths.field("model"));
				final Integer id = (Integer) a.get(AIFunctionsPaths.field("id"));
				if (model != null && (latest.get(model) == null || latest.get(model).intValue() < id.intValue()))
				{
					latest.put(model, id);
					map.put(model, a.get(AIFunctionsPaths.field("passed")) + " of " + a.get(AIFunctionsPaths.field("cases")) + " passed");
				}
			}
		}
		finally
		{
			r.close();
		}
		return map;
	}

	/** The model proposed: the one whose tests all passed, fastest first; else the first configured. */
	/** The fastest model whose tests all passed, else the fastest one OpenAI still serves, else the first one. */
	private static String preferred(final List<Labels.Llm> pLlms, final Map<String, String> pResults)
	{
		for (final String speed : new String[] { "-luna", "-terra", "-mini", "4o", "" })
		{
			for (final Labels.Llm l : pLlms)
			{
				final String r = l.model == null ? null : pResults.get(l.model);
				if (r != null && !Labels.retired(l.model) && l.model.contains(speed) && r.matches("(\\d+) of \\1 passed"))
				{
					return l.id;
				}
			}
		}
		for (final String speed : new String[] { "-terra", "-luna", "-mini", "4o", "" })
		{
			for (final Labels.Llm l : pLlms)
			{
				if (l.model != null && !Labels.retired(l.model) && l.model.contains(speed))
				{
					return l.id;
				}
			}
		}
		return pLlms.isEmpty() ? "" : pLlms.get(0).id;
	}

	private void ajax(final UserServiceAjaxContext pContext, final UserServiceAjaxResponse pResponse)
	{
		final String q = pContext.getParameter("q");
		final String ds = pContext.getParameter("ds");
		if ("datasets".equals(q) && ds != null)
		{
			pResponse.getWriter().add(TargetPicker.json(TargetPicker.datasets(pContext.getRepository(), pContext.getSession(), ds)));
		}
		else if ("tables".equals(q) && ds != null)
		{
			pResponse.getWriter().add(TargetPicker.json(TargetPicker.tables(pContext.getRepository(), ds, pContext.getParameter("dset"), pContext.getSession().getLocale())));
		}
		else
		{
			pResponse.getWriter().add("[]");
		}
	}

	private void writeFields(final StringBuilder h, final FunctionDef pFn)
	{
		h.append("<div class='card'><div class='small muted'>Table <b>").append(Html.esc(this.tableLabel)).append("</b> · Dataset <b>")
			.append(Html.esc(this.target.dataset.getLabelOrName(java.util.Locale.ENGLISH))).append("</b> · Dataspace <b>")
			.append(Html.esc(this.target.dataset.getHome().getLabelOrName(java.util.Locale.ENGLISH))).append("</b></div></div>");
		h.append("<div class='card'><h3 style='margin-top:0'>Which fields of ").append(Html.esc(this.tableLabel)).append(" should it use?</h3>")
			.append("<p class='small muted' style='margin-top:0'>We matched them by name; change any choice that is not right.</p>");
		h.append("<table class='t'><tr><th style='width:34%'>The function needs</th><th>Field of ").append(Html.esc(this.tableLabel)).append("</th></tr>");
		boolean first = true;
		for (final boolean inputs : new boolean[] { true, false })
		{
			h.append("<tr><td colspan='2' style='background:#fafafa;font-weight:600;color:#475467'>")
				.append(inputs ? "Read by the AI" : "Filled in by the AI — the user reviews each suggestion").append("</td></tr>");
			for (final FunctionDef.Slot slot : inputs ? pFn.inputs() : pFn.outputs())
			{
				final String chosen = this.mapping.getOrDefault(slot.slotId, "");
				h.append("<tr><td><b>").append(Html.esc(Labels.of(slot))).append("</b>")
					.append(slot.required ? "" : " <span class='small muted'>optional</span>").append("</td><td><select class='in' style='min-width:340px' name='aif_map_")
					.append(Html.esc(slot.slotId)).append("'><option value=''>").append(slot.required ? "Choose a field" : "Not used on this table").append("</option>");
				for (final TargetTable.Field f : this.target.fields.values())
				{
					h.append("<option value='").append(Html.esc(f.path)).append("'").append(f.path.equals(chosen) ? " selected" : "").append(">")
						.append(Html.esc(UseOnTableService.fieldLabel(f))).append("</option>");
				}
				h.append("</select>").append(chosen.isEmpty() && slot.required ? " <span class='warn small'>No matching field found: choose one</span>" : "").append("</td></tr>");
				first = false;
			}
		}
		h.append("</table>");
		h.append("<p class='small muted' style='margin:8px 0 0'>Fields read by the AI should be filled in on the record; an optional one left out is simply not sent to the AI.</p>");
		if (!pFn.settings().isEmpty())
		{
			h.append("<h3>Settings for this table</h3><table class='t'>");
			for (final FunctionDef.Slot s : pFn.settings())
			{
				final String v = this.mapping.getOrDefault(s.mappingKey(), "");
				h.append("<tr><td style='width:34%'><b>").append(Html.esc(Labels.of(s))).append("</b></td><td><input class='in' style='min-width:340px' name='aif_set_")
					.append(Html.esc(s.slotId)).append("' value='").append(Html.esc(v.isEmpty() && s.defaultValue != null ? s.defaultValue : v)).append("'></td></tr>");
			}
			h.append("</table><p class='small muted' style='margin:6px 0 0'>Written into the instructions to the AI for this table.</p>");
		}
		if (!first && !pFn.virtualOutputs().isEmpty())
		{
			h.append("<p class='small muted' style='margin:8px 0 0'>The AI also explains its suggestions; the explanations are shown in the AI Assistant and not saved: ");
			boolean f = true;
			for (final FunctionDef.Slot s : pFn.virtualOutputs())
			{
				h.append(f ? "" : ", ").append("<b>").append(Html.esc(Labels.of(s))).append("</b>");
				f = false;
			}
			h.append(".</p>");
		}
		h.append("</div>");
	}

	/** "Name", or "Main › Name" for a field inside a group. */
	static String fieldLabel(final TargetTable.Field pField)
	{
		final String label = pField.label == null || pField.label.isEmpty() ? pField.name : pField.label;
		if (!pField.relative.contains("/"))
		{
			return label;
		}
		return pField.relative.substring(0, pField.relative.lastIndexOf('/')).replace("/", " › ") + " › " + label;
	}

	private static String param(final UserServiceEventContext pContext, final String pName)
	{
		final String v = pContext.getParameter(pName);
		return v == null ? "" : v.trim();
	}

	private UserServiceEventOutcome toFields(final UserServiceEventContext pContext)
	{
		this.error = null;
		this.dataspace = UseOnTableService.param(pContext, "aif_ds");
		this.dataset = UseOnTableService.param(pContext, "aif_dset");
		this.tablePath = UseOnTableService.param(pContext, "aif_table");
		this.llm = UseOnTableService.param(pContext, "aif_llm");
		if (this.dataspace.isEmpty() || this.dataset.isEmpty() || this.tablePath.isEmpty())
		{
			this.error = "Choose a dataspace, a dataset and a table.";
			return null;
		}
		try
		{
			this.target = TargetTable.resolve(pContext.getRepository(), this.dataspace, this.dataset, this.tablePath, pContext.getSession().getLocale());
			this.tableLabel = TargetPicker.label(TargetPicker.tables(this.target.dataset, pContext.getSession().getLocale()), this.tablePath);
			final FunctionDef fn = FunctionDef.of(this.function);
			this.mapping = this.mapping == null || this.mapping.isEmpty() ? AutoMapper.map(fn, this.target) : this.mapping;
			if (!this.mapping.entrySet().stream().allMatch(e -> e.getKey().startsWith("set.") || e.getValue().isEmpty() || this.target.byPath(e.getValue()) != null))
			{
				this.mapping = AutoMapper.map(fn, this.target);
			}
			this.step = 2;
		}
		catch (final RuntimeException ex)
		{
			this.target = null;
			this.error = ex.getMessage();
		}
		return null;
	}

	private UserServiceEventOutcome toReview(final UserServiceEventContext pContext)
	{
		this.error = null;
		final FunctionDef fn = FunctionDef.of(this.function);
		final Map<String, String> chosen = new LinkedHashMap<>();
		for (final FunctionDef.Slot slot : fn.slots)
		{
			if (slot.isMapped())
			{
				chosen.put(slot.slotId, UseOnTableService.param(pContext, "aif_map_" + slot.slotId));
			}
			else if (slot.isSetting())
			{
				chosen.put(slot.mappingKey(), UseOnTableService.param(pContext, "aif_set_" + slot.slotId));
			}
		}
		this.mapping = chosen;
		final List<String> problems = AssistantXml.problems(fn, chosen, this.target);
		if (!problems.isEmpty())
		{
			this.error = problems.stream().anyMatch(x -> x.contains("is not mapped")) ? "Choose a field for every line that is not optional." : String.join(" ", problems);
			return null;
		}
		if (!Assignment.canUseOnTables(pContext.getSession(), this.function.getContainer()))
		{
			this.error = "Your EBX profile may read the AI function library but not add functions to tables. Ask a Data Steward or an administrator.";
			return null;
		}
		try
		{
			this.assignment = Integer.valueOf(Assignment.save(pContext.getSession(), this.function.getContainer(), fn, this.dataspace, this.dataset, this.target,
				chosen, this.llm, this.tableLabel));
			this.step = 3;
			this.message = null;
		}
		catch (final RuntimeException ex)
		{
			this.error = ex.getMessage();
		}
		return null;
	}

	private Assignment current(final UserServiceEventContext pEvent)
	{
		return Assignment.load(Assignment.byId(this.function.getContainer(), this.assignment.intValue()), pEvent.getRepository(), pEvent.getSession().getLocale());
	}

	@Override
	public void install(final UserServiceEventContext pEvent)
	{
		this.message = ReviewPanel.install(pEvent, this.current(pEvent));
	}

	@Override
	public void remove(final UserServiceEventContext pEvent)
	{
		this.message = ReviewPanel.remove(pEvent, this.current(pEvent));
	}

	@Override
	public void refresh(final UserServiceEventContext pEvent)
	{
		this.message = ReviewPanel.refresh(pEvent, this.current(pEvent));
	}

	@Override
	public void record(final UserServiceEventContext pEvent)
	{
		this.message = ReviewPanel.record(pEvent, this.current(pEvent));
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
