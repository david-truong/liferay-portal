/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {render, screen} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {openModal} from 'frontend-js-components-web';
import React from 'react';

import ViewHistoryButton from '../../../../src/main/resources/META-INF/resources/publications/js/components/ViewHistoryButton';

jest.mock('frontend-js-components-web', () => ({
	openModal: jest.fn(),
}));

const VIEW_HISTORY_URL =
	'http://localhost/view_timeline_history?_namespace_classNameId=1&_namespace_classPK=2';

describe('ViewHistoryButton', () => {
	afterEach(() => {
		jest.clearAllMocks();
	});

	it('opens the modification history of the entity in a modal', async () => {
		render(
			<ViewHistoryButton
				namespace="_namespace_"
				viewHistoryURL={VIEW_HISTORY_URL}
			/>
		);

		await userEvent.click(screen.getByTitle('view-history'));

		expect(openModal).toHaveBeenCalledTimes(1);
		expect(openModal).toHaveBeenCalledWith(
			expect.objectContaining({
				title: 'view-entity-modification-history',
				url: VIEW_HISTORY_URL,
			})
		);
	});
});
