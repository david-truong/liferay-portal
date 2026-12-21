<%--
/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */
--%>

<%@ include file="/publications/init.jsp" %>

<%
ViewChangesDisplayContext viewChangesDisplayContext = (ViewChangesDisplayContext)request.getAttribute(CTWebKeys.VIEW_CHANGES_DISPLAY_CONTEXT);

if (!user.isOnDemandUser()) {
	portletDisplay.setURLBack(viewChangesDisplayContext.getBackURL());
	portletDisplay.setShowBackIcon(true);
}
else {
	portletDisplay.setShowBackIcon(false);
}

renderResponse.setTitle(LanguageUtil.get(request, "review-changes"));

CTLocalizedException ctLocalizedException = null;

if (MultiSessionErrors.contains(liferayPortletRequest, CTLocalizedException.class.getName())) {
	ctLocalizedException = (CTLocalizedException)MultiSessionErrors.get(liferayPortletRequest, CTLocalizedException.class.getName());
}
%>

<c:if test="<%= ctLocalizedException != null %>">
	<aui:script>
		Liferay.Util.openToast({
			autoClose: 10000,
			message:
				'<%= HtmlUtil.escapeJS(ctLocalizedException.formatMessage(resourceBundle)) %>',
			title: '<liferay-ui:message key="error" />:',
			type: 'danger',
		});
	</aui:script>
</c:if>

<div class="publications-view-changes-wrapper">
	<div>
		<react:component
			module="{ChangeTrackingChangesToolbar} from change-tracking-web"
			props="<%= viewChangesDisplayContext.getToolbarReactData() %>"
		/>
	</div>

	<c:if test="<%= GetterUtil.getBoolean(request.getAttribute(CTWebKeys.SPLIT_RECOMMENDED)) %>">
		<clay:alert
			displayType="info"
		>
			<liferay-ui:message key="this-publication-is-large-and-may-be-easier-to-review-and-publish-in-smaller-parts" />

			<clay:link
				cssClass="alert-link"
				href="<%= viewChangesDisplayContext.getSplitURL() %>"
				label="split-publication"
			/>
		</clay:alert>
	</c:if>

	<%
	PublicationReviewDisplayContext publicationReviewDisplayContext = (PublicationReviewDisplayContext)request.getAttribute(CTWebKeys.PUBLICATION_REVIEW_DISPLAY_CONTEXT);
	%>

	<div>
		<react:component
			module="{PublicationReview} from change-tracking-web"
			props="<%= publicationReviewDisplayContext.getReactData(renderResponse) %>"
		/>
	</div>

	<div>
		<react:component
			module="{ChangeTrackingOverview} from change-tracking-web"
			props="<%= viewChangesDisplayContext.getItemsOverview() %>"
		/>
	</div>

	<clay:navigation-bar
		navigationItems="<%= viewChangesDisplayContext.getViewNavigationItems() %>"
	/>

	<aui:form action="<%= viewChangesDisplayContext.getBackURL() %>" method="post" name="fm">
		<frontend-data-set:headless-display
			apiURL="<%= viewChangesDisplayContext.getAPIURL() %>"
			bulkActionDropdownItems="<%= viewChangesDisplayContext.getBulkActionDropdownItems() %>"
			fdsActionDropdownItems="<%= viewChangesDisplayContext.getFDSActionDropdownItems() %>"
			fdsSortItemList="<%= viewChangesDisplayContext.getFDSSortItemList() %>"
			formName="fm"
			id="<%= PublicationsFDSNames.PUBLICATIONS_CHANGES %>"
			selectedItemsKey="id"
			selectionType="multiple"
			style="fluid"
		/>
	</aui:form>
</div>