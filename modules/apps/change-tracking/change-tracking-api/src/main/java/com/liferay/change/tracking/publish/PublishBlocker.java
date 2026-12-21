/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.change.tracking.publish;

import com.liferay.portal.kernel.language.LanguageUtil;

import java.io.Serializable;

import java.util.Locale;

/**
 * @author David Truong
 */
public class PublishBlocker implements Serializable {

	public static final String TYPE_EMPTY = "empty";

	public static final String TYPE_MISSING_SERVICE = "missing-service";

	public static final String TYPE_OUT_OF_DATE = "out-of-date";

	public static final String TYPE_UNRESOLVED_CONFLICTS =
		"unresolved-conflicts";

	public PublishBlocker(
		String languageKey, String message, String remediationLanguageKey,
		String type, Serializable... arguments) {

		_languageKey = languageKey;
		_message = message;
		_remediationLanguageKey = remediationLanguageKey;
		_type = type;
		_arguments = arguments;
	}

	public String getLocalizedMessage(Locale locale) {
		return LanguageUtil.format(locale, _languageKey, _arguments, false);
	}

	public String getLocalizedRemediation(Locale locale) {
		return LanguageUtil.get(locale, _remediationLanguageKey);
	}

	public String getMessage() {
		return _message;
	}

	public String getType() {
		return _type;
	}

	private final Serializable[] _arguments;
	private final String _languageKey;
	private final String _message;
	private final String _remediationLanguageKey;
	private final String _type;

}