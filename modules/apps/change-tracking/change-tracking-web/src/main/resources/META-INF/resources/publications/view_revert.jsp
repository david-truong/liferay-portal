<%--
/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */
--%>

<%@ include file="/publications/init.jsp" %>

<%
ViewRevertDisplayContext viewRevertDisplayContext = (ViewRevertDisplayContext)request.getAttribute(CTWebKeys.VIEW_REVERT_DISPLAY_CONTEXT);

CTCollection ctCollection = viewRevertDisplayContext.getCtCollection();

renderResponse.setTitle(StringBundler.concat(LanguageUtil.get(request, "revert"), ": ", ctCollection.getName()));

portletDisplay.setShowBackIcon(true);
portletDisplay.setURLBack(viewRevertDisplayContext.getRedirect());
%>

<clay:container-fluid
	cssClass="container-form-lg publications-revert-container"
	fullWidth="<%= true %>"
>
	<react:component
		module="{ChangeTrackingRevertView} from change-tracking-web"
		props="<%= viewRevertDisplayContext.getReactData() %>"
	/>
</clay:container-fluid>