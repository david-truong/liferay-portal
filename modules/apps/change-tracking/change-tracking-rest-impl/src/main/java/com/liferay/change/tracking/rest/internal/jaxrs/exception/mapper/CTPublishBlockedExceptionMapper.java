/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.change.tracking.rest.internal.jaxrs.exception.mapper;

import com.liferay.change.tracking.exception.CTPublishBlockedException;
import com.liferay.change.tracking.publish.PublishBlocker;
import com.liferay.petra.function.transform.TransformUtil;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.vulcan.accept.language.AcceptLanguage;
import com.liferay.portal.vulcan.jaxrs.exception.mapper.BaseExceptionMapper;
import com.liferay.portal.vulcan.jaxrs.exception.mapper.Problem;

import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;

import java.util.List;
import java.util.Locale;

import org.osgi.service.component.annotations.Component;

/**
 * @author David Truong
 */
@Component(
	property = {
		"osgi.jaxrs.application.select=(osgi.jaxrs.name=Liferay.Change.Tracking.REST)",
		"osgi.jaxrs.extension=true",
		"osgi.jaxrs.name=Liferay.Change.Tracking.REST.CTPublishBlockedExceptionMapper"
	},
	service = ExceptionMapper.class
)
public class CTPublishBlockedExceptionMapper
	extends BaseExceptionMapper<CTPublishBlockedException> {

	@Override
	protected Problem getProblem(
		CTPublishBlockedException ctPublishBlockedException) {

		Locale locale = _acceptLanguage.getPreferredLocale();
		List<PublishBlocker> publishBlockers =
			ctPublishBlockedException.getPublishBlockers();

		return new Problem(
			StringUtil.merge(
				TransformUtil.transform(
					publishBlockers,
					publishBlocker -> publishBlocker.getLocalizedRemediation(
						locale)),
				StringPool.SPACE),
			Response.Status.BAD_REQUEST,
			StringUtil.merge(
				TransformUtil.transform(
					publishBlockers,
					publishBlocker -> publishBlocker.getLocalizedMessage(
						locale)),
				StringPool.SPACE),
			CTPublishBlockedException.class.getName());
	}

	@Context
	private AcceptLanguage _acceptLanguage;

}