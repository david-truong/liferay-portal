/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import '@testing-library/jest-dom';
import {render, screen} from '@testing-library/react';
import React from 'react';

import PublishBlockersAlert from '../../../../src/main/resources/META-INF/resources/publications/js/components/PublishBlockersAlert';

describe('PublishBlockersAlert', () => {
	it('renders every publish blocker with its remediation', () => {
		render(
			<PublishBlockersAlert
				publishBlockers={[
					{
						message: 'Publication is out of date.',
						remediation: 'Reactivate the publication.',
						type: 'out-of-date',
					},
					{
						message: 'Service is missing.',
						remediation: 'Deploy the module.',
						type: 'missing-service',
					},
				]}
			/>
		);

		expect(screen.getByText('unable-to-publish')).toBeInTheDocument();
		expect(
			screen.getByText('Publication is out of date.')
		).toBeInTheDocument();
		expect(
			screen.getByText('Reactivate the publication.')
		).toBeInTheDocument();
		expect(screen.getByText('Service is missing.')).toBeInTheDocument();
		expect(screen.getByText('Deploy the module.')).toBeInTheDocument();
	});

	it('renders nothing without publish blockers', () => {
		const {container} = render(<PublishBlockersAlert publishBlockers={[]} />);

		expect(container).toBeEmptyDOMElement();
	});
});
