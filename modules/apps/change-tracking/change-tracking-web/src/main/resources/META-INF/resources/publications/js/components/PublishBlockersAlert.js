/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import ClayAlert from '@clayui/alert';
import React from 'react';

export default function PublishBlockersAlert({publishBlockers, spritemap}) {
	if (!publishBlockers || !publishBlockers.length) {
		return null;
	}

	return (
		<ClayAlert
			displayType="danger"
			spritemap={spritemap}
			title={Liferay.Language.get('unable-to-publish')}
		>
			<ul className="mb-0 pl-3">
				{publishBlockers.map((publishBlocker, index) => (
					<li key={index}>
						<div>{publishBlocker.message}</div>

						{publishBlocker.remediation && (
							<div className="text-secondary">
								{publishBlocker.remediation}
							</div>
						)}
					</li>
				))}
			</ul>
		</ClayAlert>
	);
}
