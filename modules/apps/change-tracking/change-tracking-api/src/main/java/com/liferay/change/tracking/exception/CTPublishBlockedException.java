/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.change.tracking.exception;

import com.liferay.change.tracking.publish.PublishBlocker;
import com.liferay.petra.function.transform.TransformUtil;
import com.liferay.portal.kernel.exception.PortalException;
import com.liferay.portal.kernel.util.ListUtil;
import com.liferay.portal.kernel.util.StringUtil;

import java.util.List;
import java.util.Objects;

/**
 * @author David Truong
 */
public class CTPublishBlockedException extends PortalException {

	public CTPublishBlockedException(List<PublishBlocker> publishBlockers) {
		super(
			StringUtil.merge(
				TransformUtil.transform(
					publishBlockers, PublishBlocker::getMessage),
				"; "));

		_publishBlockers = publishBlockers;
	}

	public List<PublishBlocker> getPublishBlockers() {
		return _publishBlockers;
	}

	public boolean hasPublishBlocker(String type) {
		return ListUtil.exists(
			_publishBlockers,
			publishBlocker -> Objects.equals(publishBlocker.getType(), type));
	}

	private final List<PublishBlocker> _publishBlockers;

}