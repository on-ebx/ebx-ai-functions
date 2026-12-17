package com.on.ebx.aifunctions;

import com.onwbp.adaptation.Adaptation;

import java.text.SimpleDateFormat;
import java.util.Locale;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.orchestranetworks.instance.Repository;
import com.orchestranetworks.service.Session;
import com.orchestranetworks.ui.UIButtonSpec;
import com.orchestranetworks.userservice.UserServiceDisplayConfigurator;
import com.orchestranetworks.userservice.UserServiceEventContext;
import com.orchestranetworks.userservice.UserServicePaneWriter;

/**
 * The review of a function used on a table, shared by "Use on a table" (last step) and "Review and install": what the
 * function reads, what it asks the AI, what it fills in, where; then Install / Remove on the same screen.
 * <p>
 * Module models are installed by the server (file next to the XSD, backup under the EBX home). Data model assistant
 * models are installed from the page with EBX's own data-model tools, under the user's own rights, and the outcome is
 * posted back with a hidden button.
 */
final class ReviewPanel
{
	static final String INSTALL = "aif_install";
	static final String REMOVE = "aif_remove";
	static final String RECORD = "aif_record";
	static final String REFRESH = "aif_refresh";
	/** Administration › Technical configuration › Development tools (Refresh updated data models). */
	static final String REFRESH_URL = "/ebx-ui/ui/advanced/admin";

	private ReviewPanel()
	{
	}

	/** The hidden buttons the page's own buttons press. */
	static UIButtonSpec[] hiddenButtons(final UserServiceDisplayConfigurator pConfigurator, final Handler pHandler)
	{
		final UIButtonSpec install = pConfigurator.newSubmitButton("Install", pEvent -> {
			pHandler.install(pEvent);
			return null;
		});
		install.setId(ReviewPanel.INSTALL);
		final UIButtonSpec remove = pConfigurator.newSubmitButton("Remove", pEvent -> {
			pHandler.remove(pEvent);
			return null;
		});
		remove.setId(ReviewPanel.REMOVE);
		final UIButtonSpec record = pConfigurator.newSubmitButton("Record", pEvent -> {
			pHandler.record(pEvent);
			return null;
		});
		record.setId(ReviewPanel.RECORD);
		final UIButtonSpec refresh = pConfigurator.newSubmitButton("Refresh", pEvent -> {
			pHandler.refresh(pEvent);
			return null;
		});
		refresh.setId(ReviewPanel.REFRESH);
		return new UIButtonSpec[] { install, remove, record, refresh };
	}

	/** What the hidden buttons do; implemented once here, the services only keep the record id. */
	interface Handler
	{
		void install(UserServiceEventContext pEvent);

		void remove(UserServiceEventContext pEvent);

		void record(UserServiceEventContext pEvent);

		void refresh(UserServiceEventContext pEvent);
	}

	static String refresh(final UserServiceEventContext pEvent, final Assignment pA)
	{
		try
		{
			return pA.refreshModels(pEvent.getSession(), pEvent.getRepository())
				+ " The function is active: open a record of the " + pA.tableLabel + " table, then Actions \u203a AI Assistant.";
		}
		catch (final RuntimeException ex)
		{
			return "!" + ex.getMessage();
		}
	}

	/** Shared implementation: returns a message for the page (null = nothing to say), errors as "!" + text. */
	static String install(final UserServiceEventContext pEvent, final Assignment pA)
	{
		try
		{
			return pA.installModule(pEvent.getSession(), pEvent.getRepository());
		}
		catch (final Exception ex)
		{
			return "!" + (ex.getMessage() == null ? ex.toString() : ex.getMessage());
		}
	}

	static String remove(final UserServiceEventContext pEvent, final Assignment pA)
	{
		try
		{
			return pA.removeModule(pEvent.getSession(), pEvent.getRepository());
		}
		catch (final Exception ex)
		{
			return "!" + (ex.getMessage() == null ? ex.toString() : ex.getMessage());
		}
	}

	/** Records the outcome of an installation done in the page (data model assistant models). */
	static String record(final UserServiceEventContext pEvent, final Assignment pA)
	{
		final String status = pEvent.getParameter("aif_r_status");
		final String msg = pEvent.getParameter("aif_r_msg");
		Integer fid = null;
		try
		{
			fid = Integer.valueOf(pEvent.getParameter("aif_r_id"));
		}
		catch (final RuntimeException ex)
		{
			// none
		}
		if (status == null || !status.matches("INSTALLED|REMOVED|FAILED"))
		{
			return null;
		}
		try
		{
			pA.update(pEvent.getSession(), status, "FAILED".equals(status) ? pA.installedId : fid, msg);
		}
		catch (final RuntimeException ex)
		{
			return "!" + ex.getMessage();
		}
		return "FAILED".equals(status) ? "!" + msg : msg;
	}

	/** The page. pMessage: the outcome of the last action ("!" = error). */
	static void write(final UserServicePaneWriter pWriter, final Assignment pA, final Repository pRepository, final Session pSession, final String pMessage)
	{
		final StringBuilder h = new StringBuilder();
		if (pA.failure != null)
		{
			pWriter.add(Html.STYLE + "<div class='aif'>" + Html.banner("ko", "<b>This use of the function cannot be shown.</b> " + Html.esc(pA.failure)) + "</div>");
			return;
		}
		final Labels.Llm llm = Labels.llm(pRepository, pA.llm);
		final String table = pA.tableLabel;
		h.append(Html.STYLE).append("<div class='aif'>");
		if (pMessage != null && pMessage.startsWith("!"))
		{
			h.append(Html.banner("ko", "<b>That did not work.</b> " + Html.esc(pMessage.substring(1))));
		}
		else if (pMessage != null && !pMessage.isEmpty() && !pA.isDma())
		{
			h.append(Html.banner("info", Html.esc(pMessage)));
		}
		final boolean admin = Assignment.canWriteModuleFiles(pSession);
		final String openTable = "<a class='btn primary' href='#' onclick=\"window.top.location.href=" + Html.esc(Html.js(pA.tableUrl()))
			+ ";return false;\">Open the " + Html.esc(table) + " table</a>";
		if (!pA.problems.isEmpty())
		{
			h.append(Html.banner("ko", "<b>Some fields still need to be chosen.</b><ul style='margin:4px 0 0 18px;padding:0'>"
				+ ReviewPanel.items(pA.problems) + "</ul>Use <b>Use on a table</b> on the function again to choose them."));
		}
		else if (pA.isInstalled() && pA.isDma())
		{
			h.append("<div class='banner ok'><div class='grow'><b>Installed and active.</b> “").append(Html.esc(pA.function.name))
				.append("” is in the AI Assistant of the <b>").append(Html.esc(table)).append("</b> table: open a record, then <b>Actions › AI Assistant</b>.")
				.append("<div class='small'>").append(ReviewPanel.when(pA)).append("</div></div><div>").append(openTable).append("</div></div>");
			h.append("<div id='aif_upd' class='banner warn' style='display:none'><div class='grow'><b>The function has changed since it was installed</b> "
				+ "(its instructions, fields or AI model). <b>Update</b> applies the current version to the table.</div></div>");
		}
		else if (pA.isInstalled())
		{
			// module model
			final boolean dev = AIFunctionsPaths.developmentMode();
			if (pA.isActive())
			{
				h.append("<div class='banner ok'><div class='grow'><b>Installed and active.</b> \u201c").append(Html.esc(pA.function.name))
					.append("\u201d is in the AI Assistant of the <b>").append(Html.esc(table)).append("</b> table: open a record, then <b>Actions \u203a AI Assistant</b>.")
					.append("<div class='small'>").append(ReviewPanel.when(pA)).append("</div></div><div>").append(openTable).append("</div></div>");
			}
			else if (pA.upToDate())
			{
				h.append("<div class='banner warn'><div class='grow'><b>Saved, not active yet.</b> \u201c").append(Html.esc(pA.function.name))
					.append("\u201d is written in the data model of the <b>").append(Html.esc(table)).append("</b> table; EBX uses it once it reloads that data model.<div class='small'>");
				if (admin && dev)
				{
					h.append("<b>Activate now</b> reloads the updated data models (a few seconds, no restart).");
				}
				else if (admin)
				{
					h.append("This EBX runs in production mode: the change takes effect at the next restart of EBX.");
				}
				else
				{
					h.append("Ask an EBX administrator to activate it: open this page and click <b>Activate now</b>, or restart EBX.");
				}
				h.append(ReviewPanel.when(pA)).append("</div></div><div style='display:flex;flex-direction:column;gap:6px'>");
				if (admin && dev)
				{
					h.append("<button type='button' class='btn primary' id='aif_act' onclick=\"this.disabled=true;this.textContent='Activating\u2026';aifClick('")
						.append(ReviewPanel.REFRESH).append("');\">Activate now</button>");
				}
				h.append("</div></div>");
			}
			else
			{
				h.append(Html.banner("warn", "<b>The function has changed since it was installed</b> (its instructions, fields or AI model). <b>Update</b> writes "
					+ "the current version to the data model" + (admin && dev ? " and activates it." : ".")));
			}
		}
		else if ("FAILED".equals(pA.status))
		{
			h.append(Html.banner("ko", "<b>The last installation did not finish.</b> " + Html.esc(pA.lastMessage) + ReviewPanel.when(pA)));
		}
		else if ("REMOVED".equals(pA.status))
		{
			h.append(Html.banner("info", "<b>Removed from the table.</b> You can install it again at any time." + ReviewPanel.when(pA)));
		}
		else
		{
			h.append(Html.banner("info", "<b>Ready to install.</b> Check what the function will do on the " + Html.esc(table)
				+ " table, then install it. Nothing has been changed yet."
				+ (pA.merge != null && pA.merge.adopted ? " A function of the same name is already on this table: installing replaces it and keeps its number." : "")));
		}
		// actions
		if (pA.problems.isEmpty())
		{
			final boolean writable = pA.isDma() || pA.moduleFilesWritable();
			final boolean allowed = pA.isDma() || admin && writable;
			h.append("<div class='card'><div style='display:flex;gap:8px;align-items:center;flex-wrap:wrap'>");
			final String installJs = pA.isDma() ? "aifInstall();" : "aifClick('" + ReviewPanel.INSTALL + "');";
			final String removeJs = pA.isDma() ? "aifRemove();" : "aifClick('" + ReviewPanel.REMOVE + "');";
			final boolean showInstall = !pA.isInstalled() || !pA.isDma() && !pA.upToDate();
			if (showInstall)
			{
				h.append("<button type='button' class='btn primary' id='aif_go' onclick=\"").append(installJs).append("\"").append(allowed ? "" : " disabled")
					.append(">").append(pA.isInstalled() ? "Update on the " : "Install on the ").append(Html.esc(table)).append(" table</button>");
			}
			else if (pA.isDma())
			{
				// shown by the page when the installed definition differs from the current one
				h.append("<button type='button' class='btn primary' id='aif_go' style='display:none' onclick=\"").append(installJs).append("\">Update on the ")
					.append(Html.esc(table)).append(" table</button>");
			}
			if (pA.isInstalled())
			{
				h.append("<button type='button' class='btn danger' id='aif_rm'").append(allowed ? "" : " disabled").append(" onclick=\"if(this.dataset.c){")
					.append(removeJs).append("}else{this.dataset.c='1';this.textContent='Click again to remove';}\">Remove from the table</button>");
			}
			h.append("<button type='button' class='btn' id='aif_pkg' onclick='aifPkg()' title='Nothing is changed on the server: an administrator imports the package'>")
				.append("Download a package for the data model administrator</button>");
			h.append("<span class='small muted'>");
			if (!writable)
			{
				h.append("The files of this data model cannot be changed on this server (").append(Html.esc(pA.target.modelDescription()))
					.append(", read-only, as on SaaS): download the package and give it to the data model administrator.");
			}
			else if (!allowed)
			{
				h.append("This data model is a file in a module: only an EBX administrator can install, update or remove functions on it. "
					+ "Ask an administrator to open this page, or download the package for them.");
			}
			else if (pA.isDma())
			{
				h.append(pA.isInstalled() ? "Up to date. " : "").append("Installing or removing changes the data model “").append(Html.esc(pA.publication()))
					.append("” and publishes it at once, with your rights in EBX.");
			}
			else
			{
				h.append(pA.isInstalled() && pA.upToDate() ? "Up to date. " : "")
					.append("Installing writes the data model's AI Assistant file (a copy of the previous file is kept)")
					.append(AIFunctionsPaths.developmentMode() ? " and reloads the data model at once." : "; EBX uses it after its next restart.");
			}
			h.append("</span></div><div id='aif_log' class='log'></div><div id='aif_pkgdone'></div></div>");
		}
		// what and where
		h.append("<div class='card'><h2>").append(Html.esc(pA.function.name)).append("</h2><p class='lead' style='margin-bottom:8px'>")
			.append(Html.esc(pA.function.description)).append("</p><div class='small muted'>Table <b>").append(Html.esc(table))
			.append("</b> · Dataset <b>").append(Html.esc(pA.datasetLabel)).append("</b> · Dataspace <b>").append(Html.esc(pA.dataspaceLabel))
			.append("</b></div></div>");
		// the flow
		h.append("<div class='flow'><div class='step'><h4>The AI reads</h4>");
		for (final FunctionDef.Slot s : pA.function.inputs())
		{
			if (s.required || AssistantXml.used(s, pA.mapping))
			{
				h.append(ReviewPanel.item(pA, s, "in"));
			}
		}
		for (final FunctionDef.Slot s : pA.function.settings())
		{
			h.append("<div class='item'><b>").append(Html.esc(AssistantXml.setting(s, pA.mapping))).append("</b><span>")
				.append(Html.esc(Labels.of(s))).append(" (setting for this table)</span></div>");
		}
		h.append(ReviewPanel.leftOut(pA, pA.function.inputs()));
		h.append("<div class='small muted'>These fields should be filled in on the record.</div></div><div class='arrow'>→</div>");
		h.append("<div class='step'><h4>What it asks the AI</h4><div style='margin:0 0 8px'>").append(Html.chip("", llm.display()))
			.append(Labels.modelHint(llm.model).isEmpty() ? "" : "<span class='small muted'>" + Html.esc(Labels.modelHint(llm.model)) + "</span>")
			.append("</div><div class='prompt'>").append(Html.esc(AssistantXml.prompt(pA.function, pA.mapping, pA.target)))
			.append("</div></div><div class='arrow'>→</div>");
		h.append("<div class='step'><h4>It suggests</h4>");
		for (final FunctionDef.Slot s : pA.function.outputs())
		{
			if (s.required || AssistantXml.used(s, pA.mapping))
			{
				h.append(ReviewPanel.item(pA, s, "out"));
			}
		}
		h.append(ReviewPanel.leftOut(pA, pA.function.outputs()));
		if (!pA.function.virtualOutputs().isEmpty())
		{
			h.append("<h4 style='margin-top:12px'>And explains (shown, not saved)</h4>");
			for (final FunctionDef.Slot s : pA.function.virtualOutputs())
			{
				h.append("<div class='item'><b>").append(Html.esc(Labels.of(s))).append("</b></div>");
			}
		}
		h.append("<div class='small muted'>The user reviews each suggestion before it is saved.</div></div></div>");
		// other functions on the table
		h.append("<div class='card'><h3 style='margin-top:0'>Other AI Assistant functions on this table</h3><div id='aif_others' class='small'>");
		if (!pA.isDma() && pA.merge != null)
		{
			int n = 0;
			for (final AssistantXml.Existing e : pA.merge.existing)
			{
				if (!e.ours && (e.tablePath == null || e.tablePath.equals(pA.target.tablePath)))
				{
					h.append(n++ == 0 ? "" : " ").append(Html.chip("", e.label));
				}
			}
			h.append(n == 0 ? "<span class='muted'>None.</span>" : " <span class='muted'>— kept as they are.</span>");
		}
		else
		{
			h.append("<span class='muted'>Loading…</span>");
		}
		h.append("</div></div>");
		h.append("<details><summary>View XML</summary><p class='small muted'>The AI Assistant definition that ")
			.append(pA.isInstalled() ? "was" : "will be").append(" added to the data model.</p><pre>").append(Html.esc(pA.xml())).append("</pre></details>");
		h.append("<input type='hidden' name='aif_r_status' id='aif_r_status'><input type='hidden' name='aif_r_id' id='aif_r_id'>")
			.append("<input type='hidden' name='aif_r_msg' id='aif_r_msg'>");
		h.append("<style>#").append(ReviewPanel.INSTALL).append(",#").append(ReviewPanel.REMOVE).append(",#").append(ReviewPanel.RECORD).append(",#")
			.append(ReviewPanel.REFRESH).append("{display:none!important}</style>");
		h.append("</div>");
		pWriter.add(h.toString());
		pWriter.addJS(Html.JS);
		pWriter.addJS(ReviewPanel.js(pA));
		if (pA.problems.isEmpty())
		{
			final Adaptation bindingRecord = pA.record;
			final String url = pWriter.getURLForAjaxRequest((pContext, pResponse) -> pResponse.getWriter()
				.add(ReviewPanel.packageAjax(pContext, bindingRecord)));
			pWriter.addJS(ReviewPanel.packageJs(pA, url));
		}
	}

	private static String when(final Assignment pA)
	{
		if (pA.lastActionAt == null)
		{
			return "";
		}
		return " <span class='muted'>(" + new SimpleDateFormat("MMM d, yyyy 'at' h:mm a", Locale.ENGLISH).format(pA.lastActionAt)
			+ (pA.lastActionBy == null ? "" : " by " + Html.esc(pA.lastActionBy)) + ")</span>";
	}

	private static String items(final java.util.List<String> pList)
	{
		final StringBuilder b = new StringBuilder();
		for (final String s : pList)
		{
			b.append("<li>").append(Html.esc(s)).append("</li>");
		}
		return b.toString();
	}

	/** The optional inputs or outputs this table has no field for: named, so that nobody wonders where they went. */
	private static String leftOut(final Assignment pA, final java.util.List<FunctionDef.Slot> pSlots)
	{
		final java.util.List<String> names = new java.util.ArrayList<>();
		for (final FunctionDef.Slot s : pSlots)
		{
			if (!s.required && !AssistantXml.used(s, pA.mapping))
			{
				names.add(Labels.of(s));
			}
		}
		return names.isEmpty() ? ""
			: "<div class='small muted' style='margin:6px 0'>Optional, not used on this table (no field chosen for them): " + Html.esc(String.join(", ", names))
				+ ". Choose a field for any of them in step 2.</div>";
	}

	private static String item(final Assignment pA, final FunctionDef.Slot pSlot, final String pKind)
	{
		final TargetTable.Field f = pA.target.byPath(pA.mapping.getOrDefault(pSlot.slotId, ""));
		final String own = Labels.of(pSlot);
		if (f == null)
		{
			return "<div class='item'><b class='ko'>Not chosen</b><span>for " + Html.esc(own) + "</span></div>";
		}
		final String label = f.label == null || f.label.isEmpty() ? f.name : f.label;
		final String group = f.relative.contains("/") ? f.relative.substring(0, f.relative.lastIndexOf('/')).replace("/", " › ") + " › " : "";
		return "<div class='item'><b>" + Html.esc(label) + "</b><span>" + Html.esc(group.isEmpty() ? "" : group + label)
			+ (label.equalsIgnoreCase(own) ? "" : (group.isEmpty() ? "" : " · ") + "as " + Html.esc(own.toLowerCase(Locale.ENGLISH))) + "</span></div>";
	}

	/** The page side of "Download a package": export (data model assistant models), send, save the file. */
	private static String packageJs(final Assignment pA, final String pUrl)
	{
		return "window.aifPkgUrl=" + Html.js(pUrl) + ";"
			+ "window.aifPost=async function(url,params){var r=await fetch(url,{method:'POST',credentials:'same-origin',body:new URLSearchParams(params)});"
			+ "var t=await r.text();var m=t.match(/<!\\[CDATA\\[([\\s\\S]*)\\]\\]>/);return m?m[1]:t;};"
			+ "window.aifB64=function(buf){var b=new Uint8Array(buf),s='';for(var i=0;i<b.length;i+=32768){s+=String.fromCharCode.apply(null,b.subarray(i,i+32768));}return btoa(s);};"
			+ "window.aifSaveZip=function(name,b64){var s=atob(b64),b=new Uint8Array(s.length);for(var i=0;i<s.length;i++)b[i]=s.charCodeAt(i);"
			+ "var u=URL.createObjectURL(new Blob([b],{type:'application/zip'})),a=document.createElement('a');a.href=u;a.download=name;document.body.appendChild(a);a.click();"
			+ "setTimeout(function(){URL.revokeObjectURL(u);a.remove();},4000);};"
			+ "window.aifPkg=async function(){var k=document.getElementById('aif_pkg');k.disabled=true;var d=document.getElementById('aif_pkgdone');d.innerHTML='';try{var p={op:'package'};"
			+ (pA.isDma()
				? "aifLog('Exporting the data model with your rights in EBX…');var m=await aifModel();var e=await aifOp(m,'export_data_model',{});"
					+ "if(!e.url)throw new Error('the export gave no download link.');var r=await fetch(e.url,{credentials:'same-origin'});"
					+ "if(!r.ok)throw new Error('the export could not be read ('+r.status+').');p.model=m;p.zip=aifB64(await r.arrayBuffer());"
				: "")
			+ "aifLog('Adding the function to the AI Assistant file of the package…');var o=JSON.parse(await aifPost(aifPkgUrl,p));if(o.error)throw new Error(o.error);"
			+ "aifSaveZip(o.name,o.zip);aifLog('Downloaded '+o.name+' ('+o.entries.length+' files).');"
			+ "var h=document.createElement('div');h.className='banner ok';h.style.marginTop='10px';var g=document.createElement('div');g.className='grow';"
			+ "var t=document.createElement('b');t.textContent='Package ready: '+o.name;g.appendChild(t);var q=document.createElement('div');q.className='small';q.textContent=o.howto;g.appendChild(q);"
			+ "var f=document.createElement('div');f.className='small muted';f.textContent='Files: '+o.entries.join(', ')+'. Changed: '+o.changed+'.';g.appendChild(f);h.appendChild(g);d.appendChild(h);"
			+ "}catch(x){aifLog('Stopped: '+x.message,true);}k.disabled=false;};";
	}

	/** Builds the package (server side). Answers JSON: name, zip (base64), entries, changed, howto; or error. */
	private static String packageAjax(final com.orchestranetworks.userservice.UserServiceAjaxContext pContext, final Adaptation pBinding)
	{
		final ObjectNode out = AIFunctionsInstaller.MAPPER.createObjectNode();
		try
		{
			if (!"package".equals(pContext.getParameter("op")))
			{
				throw new IllegalArgumentException("Unknown request.");
			}
			final Assignment a = Assignment.load(pBinding, pContext.getRepository(), pContext.getSession().getLocale());
			if (a.failure != null)
			{
				throw new IllegalStateException(a.failure);
			}
			if (!a.problems.isEmpty())
			{
				throw new IllegalStateException(String.join(" ", a.problems));
			}
			final ModelPackage.Result r;
			if (a.isDma())
			{
				final String zip = pContext.getParameter("zip");
				if (zip == null || zip.isEmpty())
				{
					throw new IllegalStateException("The data model export did not reach the server.");
				}
				r = ModelPackage.forDma(a, java.util.Base64.getDecoder().decode(zip), pContext.getParameter("model"));
				out.put("howto", ModelPackage.howToDma(a));
			}
			else
			{
				r = ModelPackage.forModule(a, pContext.getSession().getLocale());
				out.put("howto", "Give the package to the data model administrator: its README says where the AI Assistant file goes in the module, then the module is built and deployed.");
			}
			out.put("name", r.fileName);
			out.put("zip", java.util.Base64.getEncoder().encodeToString(r.zip));
			out.put("changed", r.assistantEntry + " (AI Assistant function " + r.functionId + (r.replaced ? ", updated" : ", added") + ")");
			r.entries.forEach(out.putArray("entries")::add);
			try
			{
				final String status = a.status == null || a.status.matches("DRAFT|PREVIEWED|REMOVED|FAILED|EXPORTED") ? "EXPORTED" : a.status;
				a.update(pContext.getSession(), status, a.installedId, "Package " + r.fileName + " prepared for the data model administrator (AI Assistant function "
					+ r.functionId + " in " + r.assistantEntry + ").");
			}
			catch (final RuntimeException ex)
			{
				// a profile that may not change the library still gets the package
			}
		}
		catch (final Exception ex)
		{
			out.removeAll();
			out.put("error", ex.getMessage() == null ? ex.toString() : ex.getMessage());
		}
		return out.toString();
	}

	private static String js(final Assignment pA)
	{
		final StringBuilder j = new StringBuilder();
		j.append("window.aifClick=function(id){var b=document.getElementById(id);if(b){var g=document.getElementById('aif_go');if(g)g.disabled=true;b.click();}};");
		j.append("window.aifLog=function(t,bad){var l=document.getElementById('aif_log');if(l){var d=document.createElement('div');d.textContent=t;if(bad)d.className='ko';l.appendChild(d);}};");
		j.append("window.aifRecord=function(s,id,m){document.getElementById('aif_r_status').value=s;document.getElementById('aif_r_id').value=id||'';"
			+ "document.getElementById('aif_r_msg').value=m||'';document.getElementById('" + ReviewPanel.RECORD + "').click();};");
		if (!pA.isDma() || !pA.problems.isEmpty())
		{
			return j.toString();
		}
		final ObjectNode cfg = AIFunctionsInstaller.MAPPER.createObjectNode();
		cfg.put("pub", pA.publication());
		cfg.put("table", pA.tableLabel);
		cfg.put("fid", pA.installedId == null ? "" : String.valueOf(pA.installedId));
		cfg.put("installed", pA.isInstalled());
		cfg.set("args", pA.mcpArguments());
		j.append("window.aifCfg=").append(cfg.toString().replace("</", "<\\/")).append(";");
		j.append("window.aifMcp=async function(name,args){var r=await fetch('/ebx-assistant/mcp/v1/data-model',{method:'POST',credentials:'same-origin',"
			+ "headers:{'Content-Type':'application/json','Accept':'application/json, text/event-stream'},body:JSON.stringify({jsonrpc:'2.0',id:Date.now(),method:'tools/call',params:{name:name,arguments:args}})});"
			+ "var t=(await r.text()).trim();if(r.status!==200)throw new Error('the data model service answered '+r.status+'. Are you allowed to change data models?');"
			+ "if(t.indexOf('data:')===0||t.indexOf('\\ndata:')>0){t=t.split('\\n').filter(function(l){return l.indexOf('data:')===0;}).map(function(l){return l.slice(5);}).join('');}"
			+ "var x=JSON.parse(t);if(x.error)throw new Error(x.error.message);var c=x.result&&x.result.content&&x.result.content[0]?x.result.content[0].text:'{}';"
			+ "if(x.result&&x.result.isError)throw new Error(c);try{return JSON.parse(c);}catch(e){return {text:c};}};");
		j.append("window.aifQ=function(m,op,a){return aifMcp('execute_query',{data_model_name:m,operation:op,arguments_json:JSON.stringify(a||{})});};");
		j.append("window.aifOp=async function(m,op,a){var o=await aifMcp('execute_operation',{data_model_name:m,operation:op,arguments_json:JSON.stringify(a||{})});"
			+ "if(o.refused||o.found===false)throw new Error(o.message||(op+' was refused'));return o;};");
		j.append("window.aifModel=async function(){var m=await aifMcp('list_data_models',{});var l=m.dataModels||[];for(var i=0;i<l.length;i++){"
			+ "if(l[i].name===aifCfg.pub||(l[i].publications||[]).indexOf(aifCfg.pub)>=0)return l[i].name;}throw new Error('the data model of “'+aifCfg.pub+'” was not found.');};");
		j.append("window.aifFind=function(fns){var c=aifCfg,id=null;(fns||[]).forEach(function(f){if((c.fid&&String(f.id)===c.fid)||(!id&&f.tablePath===c.args.table_path&&f.label===c.args.documentation.label))id=String(f.id);});return id;};");
		j.append("window.aifPublish=async function(m){aifLog('Publishing the data model so its datasets get the change…');var p=await aifMcp('publish_data_model',{data_model_name:m});"
			+ "if(p.published===false||p.refused||p.found===false)throw new Error(p.message||'the data model could not be published.');};");
		j.append("window.aifBusy=function(){['aif_go','aif_rm'].forEach(function(i){var b=document.getElementById(i);if(b)b.disabled=true;});};");
		j.append("window.aifInstall=async function(){aifBusy();try{aifLog('Finding the data model…');var m=await aifModel();"
			+ "var e=await aifQ(m,'get_extension_config');if((e.enabledExtensions||[]).indexOf('assistant')<0){aifLog('Turning on the AI Assistant for this data model…');await aifOp(m,'enable_extension',{extension:'assistant'});}"
			+ "aifLog('Adding the function to the '+aifCfg.table+' table…');var cur=await aifQ(m,'get_data_model_ai_assistant');var id=aifFind(cur.functions);"
			+ "var a=JSON.parse(JSON.stringify(aifCfg.args));if(id)a.id=id;var s=await aifOp(m,'set_ai_assistant_function',a);var nid=String(s.id||(s.function&&s.function.id)||id||'');"
			+ "await aifPublish(m);aifLog('Done.');aifRecord('INSTALLED',nid,'Added to the AI Assistant of '+aifCfg.table+' (function '+nid+' of data model '+m+'), and the model was published.');"
			+ "}catch(x){aifLog('Stopped: '+x.message,true);aifRecord('FAILED','','Installation stopped: '+x.message);}};");
		j.append("window.aifRemove=async function(){aifBusy();try{aifLog('Finding the data model…');var m=await aifModel();var cur=await aifQ(m,'get_data_model_ai_assistant');"
			+ "var id=aifFind(cur.functions);if(id){aifLog('Removing the function…');await aifOp(m,'delete_ai_assistant_function',{id:id});await aifPublish(m);}"
			+ "aifRecord('REMOVED','',id?'Removed from the AI Assistant of '+aifCfg.table+'; the data model was published.':'The function was no longer on the table.');"
			+ "}catch(x){aifLog('Stopped: '+x.message,true);aifRecord('FAILED','','Removal stopped: '+x.message);}};");
		j.append("(async function(){var o=document.getElementById('aif_others');if(!o)return;try{var m=await aifModel();var cur=await aifQ(m,'get_data_model_ai_assistant');var mine=aifFind(cur.functions);"
			+ "var l=(cur.functions||[]).filter(function(f){return f.tablePath===aifCfg.args.table_path&&String(f.id)!==mine;});"
			+ "if(aifCfg.installed){var f=(cur.functions||[]).filter(function(x){return String(x.id)===mine;})[0],a=aifCfg.args,same=!!f;"
			+ "if(f){var k=function(x){return JSON.stringify((x||[]).map(function(i){return (i.field||'')+'|'+(i.alias||'');}).sort());};"
			+ "same=f.label===a.documentation.label&&f.prompt===a.configuration.prompt&&String(f.llm)===String(a.configuration.llm)"
			+ "&&k(f.inputFields)===k(a.fields.input_fields)&&k(f.outputFields)===k(a.fields.output_fields);}"
			+ "if(!same){['aif_upd','aif_go'].forEach(function(i){var e=document.getElementById(i);if(e)e.style.display='';});}}"
			+ "o.innerHTML=l.length?l.map(function(f){var s=document.createElement('span');s.className='chip';s.textContent=f.label;return s.outerHTML;}).join(' ')+' <span class=\"muted\">— kept as they are.</span>':'<span class=\"muted\">None.</span>';"
			+ "}catch(x){o.innerHTML='';o.textContent='Could not be read: '+x.message;}})();");
		return j.toString();
	}
}
