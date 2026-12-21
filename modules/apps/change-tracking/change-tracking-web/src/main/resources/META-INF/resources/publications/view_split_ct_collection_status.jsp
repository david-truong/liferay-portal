<%--
/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2025-06
 */
--%>

<%@ include file="/publications/init.jsp" %>

<%
SplitCTCollectionDisplayContext splitCTCollectionDisplayContext = (SplitCTCollectionDisplayContext)request.getAttribute(CTWebKeys.SPLIT_CT_COLLECTION_DISPLAY_CONTEXT);

CTCollection ctCollection = splitCTCollectionDisplayContext.getCTCollection();

portletDisplay.setShowBackIcon(true);
portletDisplay.setURLBack(splitCTCollectionDisplayContext.getRedirect());

renderResponse.setTitle(LanguageUtil.format(request, "split-x", ctCollection.getName()));
%>

<clay:container-fluid
	cssClass="container-form-lg"
>
	<react:component
		props="<%= splitCTCollectionDisplayContext.getStatusReactData() %>"
		module="{ChangeTrackingSplitSummaryView} from change-tracking-web"
	/>
</clay:container-fluid>