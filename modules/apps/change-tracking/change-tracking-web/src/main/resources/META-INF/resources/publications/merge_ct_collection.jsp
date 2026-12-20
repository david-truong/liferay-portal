<%--
/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2025-06
 */
--%>

<%@ include file="/publications/init.jsp" %>

<%
MergeCTCollectionDisplayContext mergeCTCollectionDisplayContext = (MergeCTCollectionDisplayContext)request.getAttribute(CTWebKeys.MERGE_CT_COLLECTION_DISPLAY_CONTEXT);

CTCollection ctCollection = mergeCTCollectionDisplayContext.getCTCollection();

portletDisplay.setShowBackIcon(true);
portletDisplay.setURLBack(mergeCTCollectionDisplayContext.getRedirect());

renderResponse.setTitle(LanguageUtil.format(request, "merge-x-into", ctCollection.getName()));
%>

<clay:container-fluid
	cssClass="container-form-lg"
>
	<div class="sheet">
		<clay:sheet-section>
			<h2 class="sheet-title"><liferay-ui:message arguments="<%= HtmlUtil.escape(ctCollection.getName()) %>" key="merge-x-into" /></h2>

			<div class="sheet-text">
				<liferay-ui:message key="move-every-change-in-this-publication-to-another-publication" />
			</div>

			<c:if test="<%= SessionErrors.contains(renderRequest, CTCollectionStatusException.class) %>">
				<clay:alert
					displayType="danger"
					message="the-changes-could-not-be-moved"
				/>
			</c:if>

			<c:if test="<%= SessionErrors.contains(renderRequest, CTLocalizedException.class) %>">

				<%
				CTLocalizedException ctLocalizedException = (CTLocalizedException)SessionErrors.get(renderRequest, CTLocalizedException.class);
				%>

				<clay:alert
					displayType="danger"
					message="<%= HtmlUtil.escape(ctLocalizedException.formatMessage(resourceBundle)) %>"
				/>
			</c:if>

			<c:if test="<%= SessionErrors.contains(renderRequest, CTPublishConflictException.class) %>">
				<clay:alert
					displayType="danger"
					message="one-or-more-changes-conflict-with-existing-changes-in-the-destination-publication"
				/>
			</c:if>
		</clay:sheet-section>

		<aui:form action="<%= mergeCTCollectionDisplayContext.getMergeURL() %>" method="post" name="fm">
			<clay:select
				id='<%= liferayPortletResponse.getNamespace() + "toCTCollectionId" %>'
				label='<%= LanguageUtil.get(request, "publication") %>'
				name="toCTCollectionId"
				options="<%= mergeCTCollectionDisplayContext.getSelectOptions() %>"
			/>

			<c:if test="<%= mergeCTCollectionDisplayContext.hasDeletePermission() %>">
				<aui:input checked="<%= true %>" helpMessage="the-publication-is-only-deleted-if-every-change-was-moved" label="delete-this-publication-after-merging" name="deleteFromCTCollection" type="checkbox" />
			</c:if>

			<clay:sheet-footer>
				<aui:button disabled="<%= true %>" id="submitMerge" primary="true" type="submit" value="merge" />

				<aui:button href="<%= mergeCTCollectionDisplayContext.getRedirect() %>" type="cancel" />
			</clay:sheet-footer>
		</aui:form>
	</div>
</clay:container-fluid>

<aui:script>
	const toCTCollectionIdSelect = document.getElementById(
		'<portlet:namespace />toCTCollectionId'
	);

	toCTCollectionIdSelect.addEventListener('change', () => {
		const button = document.getElementById(
			'<portlet:namespace />submitMerge'
		);

		if (toCTCollectionIdSelect.value) {
			button.classList.remove('disabled');
			button.disabled = false;
		}
		else {
			button.classList.add('disabled');
			button.disabled = true;
		}
	});
</aui:script>