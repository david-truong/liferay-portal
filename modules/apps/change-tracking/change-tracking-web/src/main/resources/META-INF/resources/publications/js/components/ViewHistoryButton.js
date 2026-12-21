/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {ClayButtonWithIcon} from '@clayui/button';
import {openModal} from 'frontend-js-components-web';
import React from 'react';

export default function ViewHistoryButton({
	namespace,
	spritemap,
	viewHistoryURL,
}) {
	return (
		<ClayButtonWithIcon
			aria-label={Liferay.Language.get('view-history')}
			borderless
			displayType="secondary"
			onClick={() =>
				openModal({
					id: `${namespace}viewHistoryModal`,
					size: 'full-screen',
					title: Liferay.Language.get(
						'view-entity-modification-history'
					),
					url: viewHistoryURL,
				})
			}
			small
			spritemap={spritemap}
			symbol="time"
			title={Liferay.Language.get('view-history')}
		/>
	);
}
