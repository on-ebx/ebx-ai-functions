package com.on.ebx.aifunctions;

/** Styles and small HTML helpers shared by the module's screens. Everything is scoped under the class aif. */
final class Html
{
	static final String STYLE = "<style>"
		+ ".aif{font-family:inherit;color:#1d2433;max-width:1180px;line-height:1.45;font-size:13px}"
		+ ".aif h2{font-size:17px;margin:4px 0 4px;font-weight:600}"
		+ ".aif h3{margin:18px 0 8px;font-size:14px;font-weight:600}"
		+ ".aif p.lead{color:#4a5468;margin:2px 0 14px;font-size:13px}"
		+ ".aif .muted{color:#6b7385}.aif .small{font-size:12px}"
		+ ".aif .ok{color:#1a7f37;font-weight:600}.aif .ko{color:#b42318;font-weight:600}.aif .warn{color:#9a6700;font-weight:600}"
		+ ".aif .card{border:1px solid #e3e6ee;border-radius:10px;background:#fff;padding:14px 16px;margin:0 0 12px}"
		+ ".aif .banner{border-radius:10px;padding:12px 16px;margin:0 0 14px;display:flex;gap:12px;align-items:flex-start}"
		+ ".aif .banner.ok{background:#ecfdf3;border:1px solid #abefc6;color:#05603a;font-weight:400}"
		+ ".aif .banner.ko{background:#fef3f2;border:1px solid #fecdca;color:#912018;font-weight:400}"
		+ ".aif .banner.info{background:#f0f5ff;border:1px solid #c7d7fe;color:#1d3a8a}"
		+ ".aif .banner.warn{background:#fffaeb;border:1px solid #fedf89;color:#7a4b00;font-weight:400}"
		+ ".aif .banner b{font-weight:600}.aif .banner .grow{flex:1}"
		+ ".aif .chip{display:inline-block;border-radius:999px;padding:2px 10px;font-size:12px;background:#f2f4f7;color:#344054;margin:2px 4px 2px 0;border:1px solid #e4e7ec}"
		+ ".aif .chip.in{background:#eef4ff;border-color:#c7d7fe;color:#1d3a8a}"
		+ ".aif .chip.out{background:#ecfdf3;border-color:#abefc6;color:#05603a}"
		+ ".aif .chip.vout{background:#fdf2fa;border-color:#fcceee;color:#851651}"
		+ ".aif .chip.ok{background:#ecfdf3;border-color:#abefc6;color:#05603a}.aif .chip.ko{background:#fef3f2;border-color:#fecdca;color:#912018}"
		+ ".aif .chip.run{background:#fffaeb;border-color:#fedf89;color:#7a4b00}"
		+ ".aif .grid2{display:grid;grid-template-columns:1fr 1fr;gap:12px}"
		+ ".aif .grid3{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:14px}.aif .grid3 select.in{min-width:0;width:100%}"
		+ ".aif .field{display:flex;flex-direction:column;gap:4px}.aif .field label{font-weight:600;font-size:12px;color:#344054}"
		+ ".aif select.in,.aif input.in{padding:6px 8px;border:1px solid #d0d5dd;border-radius:6px;font:inherit;background:#fff;max-width:100%;min-width:220px}"
		+ ".aif select.in:disabled{background:#f9fafb;color:#98a2b3}"
		+ ".aif .flow{display:grid;grid-template-columns:1fr 34px 1.25fr 34px 1fr;align-items:stretch;gap:0;margin:4px 0 6px}"
		+ ".aif .flow .step{border:1px solid #e3e6ee;border-radius:10px;padding:12px 14px;background:#fcfcfd}"
		+ ".aif .flow .arrow{display:flex;align-items:center;justify-content:center;color:#98a2b3;font-size:20px}"
		+ ".aif .flow .step h4{margin:0 0 8px;font-size:12px;text-transform:uppercase;letter-spacing:.04em;color:#6b7385;font-weight:600}"
		+ ".aif .flow .item{padding:6px 8px;border-radius:6px;margin:0 0 6px;background:#fff;border:1px solid #eaecf0}"
		+ ".aif .flow .item b{display:block;font-weight:600}.aif .flow .item span{color:#6b7385;font-size:12px}"
		+ ".aif .prompt{white-space:pre-wrap;background:#fff;border:1px solid #eaecf0;border-radius:6px;padding:8px 10px;max-height:190px;overflow:auto;font-size:12px}"
		+ ".aif table.t{border-collapse:collapse;width:100%;margin:2px 0 4px}"
		+ ".aif table.t th,.aif table.t td{border-bottom:1px solid #eaecf0;padding:7px 8px;text-align:left;vertical-align:top}"
		+ ".aif table.t th{color:#475467;font-weight:600;font-size:12px;background:#f9fafb}"
		+ ".aif table.t tr.sel td{background:#f0f5ff}.aif table.t tr.click{cursor:pointer}.aif table.t tr.click:hover td{background:#f5f8ff}"
		+ ".aif .btn{display:inline-block;border-radius:8px;padding:7px 14px;font:inherit;font-weight:600;cursor:pointer;border:1px solid #d0d5dd;background:#fff;color:#344054;margin:0 8px 0 0;text-decoration:none}"
		+ ".aif .btn.primary{background:#6927da;border-color:#6927da;color:#fff}.aif .btn.primary:hover{background:#5720b7}"
		+ ".aif .btn.danger{color:#b42318;border-color:#fda29b}.aif .btn:disabled{opacity:.5;cursor:default}"
		+ ".aif details{margin:8px 0}.aif details summary{cursor:pointer;color:#6927da;font-weight:600}"
		+ ".aif pre{background:#f6f8fa;border:1px solid #eaecf0;border-radius:6px;padding:10px;max-height:420px;overflow:auto;font-size:12px;white-space:pre-wrap}"
		+ ".aif .bar{height:8px;background:#eaecf0;border-radius:999px;overflow:hidden;margin:6px 0}.aif .bar>div{height:100%;background:#6927da;transition:width .4s}"
		+ ".aif ul.checks{list-style:none;margin:6px 0 0;padding:0}.aif ul.checks li{padding:3px 0}"
		+ ".aif ul.checks .got{display:block;color:#6b7385;font-size:12px;margin:2px 0 0 22px}"
		+ ".aif .tc{border:1px solid #eaecf0;border-radius:10px;padding:10px 14px;margin:0 0 8px;background:#fff}"
		+ ".aif .tc.fail{border-color:#fecdca;background:#fffbfa}"
		+ ".aif .tc .head{display:flex;justify-content:space-between;gap:10px;align-items:baseline}"
		+ ".aif .kv{display:grid;grid-template-columns:max-content 1fr;gap:2px 12px;font-size:12px;margin:4px 0 0}.aif .kv dt{color:#6b7385}.aif .kv dd{margin:0}"
		+ ".aif .steps{display:flex;gap:6px;margin:0 0 14px}.aif .steps span{padding:4px 12px;border-radius:999px;background:#f2f4f7;color:#667085;font-size:12px;font-weight:600}"
		+ ".aif .steps span.on{background:#6927da;color:#fff}.aif .steps span.done{background:#ebe9fe;color:#5720b7}"
		+ ".aif .log{font-size:12px;color:#475467;margin:6px 0 0}.aif .log div{padding:1px 0}"
		// footer buttons of the module's screens (ids set on the UIButtonSpec): look like buttons, the main one filled
		+ "button[id^=aif_bp],button[id^=aif_bs]{border-radius:8px!important;padding:7px 14px!important;font-weight:600!important;cursor:pointer!important;"
		+ "box-shadow:0 1px 2px rgba(16,24,40,.08)!important;margin-right:6px!important}"
		+ "button[id^=aif_bp]{background:#6927da!important;border:1px solid #6927da!important;color:#fff!important}"
		+ "button[id^=aif_bp]:hover{background:#5720b7!important}"
		+ "button[id^=aif_bs]{background:#fff!important;border:1px solid #b9a4f3!important;color:#5720b7!important}"
		+ "button[id^=aif_bs]:hover{background:#f4f0ff!important}"
		+ ".aif .tc.running{border-color:#fedf89;background:#fffcf2}"
		+ "</style>";

	/** JS helpers: EBX wraps an AJAX answer in ebxAjaxResponse/CDATA; aifAjax returns the inner text. */
	static final String JS = "window.aifAjax=async function(url,params){var u=url;for(var k in (params||{})){u+=(u.indexOf('?')<0?'?':'&')+encodeURIComponent(k)+'='+encodeURIComponent(params[k]);}"
		+ "var r=await fetch(u,{credentials:'same-origin'});var t=await r.text();var m=t.match(/<!\\[CDATA\\[([\\s\\S]*)\\]\\]>/);return m?m[1]:t;};"
		+ "document.addEventListener('keydown',function(e){if(e.key==='Enter'&&e.target&&e.target.closest&&e.target.closest('.aif')&&e.target.tagName!=='TEXTAREA'){e.preventDefault();}},true);";

	/** Gives a footer button the module's button look: primary (filled) or secondary (outlined). */
	static com.orchestranetworks.ui.UIButtonSpec look(final com.orchestranetworks.ui.UIButtonSpec pButton, final boolean pPrimary, final String pName)
	{
		pButton.setId((pPrimary ? "aif_bp_" : "aif_bs_") + pName);
		return pButton;
	}

	private Html()
	{
	}

	/** The reverse of {@link #esc} for the five XML entities (labels read back from an XML file). */
	static String unesc(final String pText)
	{
		return pText == null ? null : pText.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'").replace("&amp;", "&");
	}

	static String esc(final String pText)
	{
		if (pText == null)
		{
			return "";
		}
		final StringBuilder out = new StringBuilder(pText.length() + 16);
		for (int i = 0; i < pText.length(); i++)
		{
			final char c = pText.charAt(i);
			switch (c)
			{
			case '<':
				out.append("&lt;");
				break;
			case '>':
				out.append("&gt;");
				break;
			case '&':
				out.append("&amp;");
				break;
			case '"':
				out.append("&quot;");
				break;
			case '\'':
				out.append("&#39;");
				break;
			default:
				out.append(c);
			}
		}
		return out.toString();
	}

	/** A JavaScript string literal (single quotes), safe inside an HTML attribute too. */
	static String js(final String pText)
	{
		final StringBuilder b = new StringBuilder("'");
		for (final char c : (pText == null ? "" : pText).toCharArray())
		{
			if (c == '\'' || c == '\\' || c == '"' || c == '<' || c == '>' || c == '&' || c < 32)
			{
				b.append(String.format("\\u%04x", (int) c));
			}
			else
			{
				b.append(c);
			}
		}
		return b.append('\'').toString();
	}

	static String status(final boolean pOk, final String pText)
	{
		return "<span class='" + (pOk ? "ok" : "ko") + "'>" + Html.esc(pText) + "</span>";
	}

	static String banner(final String pKind, final String pHtml)
	{
		return "<div class='banner " + pKind + "'><div class='grow'>" + pHtml + "</div></div>";
	}

	static String chip(final String pKind, final String pText)
	{
		return "<span class='chip " + pKind + "'>" + Html.esc(pText) + "</span>";
	}

	/** The step indicator of a guided flow; pCurrent is 1-based. */
	static String steps(final int pCurrent, final String... pLabels)
	{
		final StringBuilder b = new StringBuilder("<div class='steps'>");
		for (int i = 0; i < pLabels.length; i++)
		{
			b.append("<span class='").append(i + 1 < pCurrent ? "done" : i + 1 == pCurrent ? "on" : "").append("'>").append(i + 1).append(". ")
				.append(Html.esc(pLabels[i])).append("</span>");
		}
		return b.append("</div>").toString();
	}
}
