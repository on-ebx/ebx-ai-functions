package com.on.ebx.aifunctions;

import com.onwbp.adaptation.Adaptation;
import com.orchestranetworks.ui.selection.RecordEntitySelection;
import com.orchestranetworks.userservice.UserService;
import com.orchestranetworks.userservice.UserServiceDisplayConfigurator;
import com.orchestranetworks.userservice.UserServiceEventContext;
import com.orchestranetworks.userservice.UserServiceEventOutcome;
import com.orchestranetworks.userservice.UserServiceObjectContextBuilder;
import com.orchestranetworks.userservice.UserServiceProcessEventOutcomeContext;
import com.orchestranetworks.userservice.UserServiceSetupDisplayContext;
import com.orchestranetworks.userservice.UserServiceSetupObjectContext;
import com.orchestranetworks.userservice.UserServiceValidateContext;

/** "Review and install", on a record of "Used on tables": the review screen with Install, Update and Remove. */
final class ExportService implements UserService<RecordEntitySelection>, ReviewPanel.Handler
{
	private Adaptation binding;
	private String message;

	@Override
	public void setupObjectContext(final UserServiceSetupObjectContext<RecordEntitySelection> pContext, final UserServiceObjectContextBuilder pBuilder)
	{
		if (pContext.isInitialDisplay())
		{
			this.binding = pContext.getEntitySelection().getRecord();
		}
	}

	@Override
	public void setupDisplay(final UserServiceSetupDisplayContext<RecordEntitySelection> pContext, final UserServiceDisplayConfigurator pConfigurator)
	{
		final Assignment a = Assignment.load(this.binding, pContext.getRepository(), pContext.getSession().getLocale());
		pConfigurator.setTitle(a.function == null ? "Review and install" : "“" + a.function.name + "” on " + (a.tableLabel == null ? "a table" : "the " + a.tableLabel + " table"));
		pConfigurator.setDetectionOfLostModificationDisabled(true);
		pConfigurator.setContent((com.orchestranetworks.userservice.UserServicePane) (pPane, pWriter) -> ReviewPanel.write(pWriter, a, pContext.getRepository(),
			pContext.getSession(), this.message));
		pConfigurator.setLeftButtons(ReviewPanel.hiddenButtons(pConfigurator, this));
		pConfigurator.setRightButtons(pConfigurator.newCloseButton());
	}

	private Assignment fresh(final UserServiceEventContext pEvent)
	{
		return Assignment.load(this.binding, pEvent.getRepository(), pEvent.getSession().getLocale());
	}

	@Override
	public void install(final UserServiceEventContext pEvent)
	{
		this.message = ReviewPanel.install(pEvent, this.fresh(pEvent));
	}

	@Override
	public void remove(final UserServiceEventContext pEvent)
	{
		this.message = ReviewPanel.remove(pEvent, this.fresh(pEvent));
	}

	@Override
	public void refresh(final UserServiceEventContext pEvent)
	{
		this.message = ReviewPanel.refresh(pEvent, this.fresh(pEvent));
	}

	@Override
	public void record(final UserServiceEventContext pEvent)
	{
		this.message = ReviewPanel.record(pEvent, this.fresh(pEvent));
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
