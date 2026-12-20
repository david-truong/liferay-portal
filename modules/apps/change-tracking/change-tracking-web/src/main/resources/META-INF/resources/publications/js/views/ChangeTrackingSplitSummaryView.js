/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2025-06
 */

import ClayAlert from '@clayui/alert';
import ClayLabel from '@clayui/label';
import ClayLink from '@clayui/link';
import ClayLoadingIndicator from '@clayui/loading-indicator';
import {fetch, sub} from 'frontend-js-web';
import React, {useEffect, useState} from 'react';

export default function ChangeTrackingSplitSummaryView({
	ctCollectionName,
	getStatusURL,
	reviewURL,
}) {
	const [status, setStatus] = useState({status: 'in-progress'});

	useEffect(() => {
		let timeoutId = null;
		let unmounted = false;

		const poll = () => {
			fetch(getStatusURL)
				.then((response) => response.json())
				.then((json) => {
					if (unmounted) {
						return;
					}

					if (json.status === 'in-progress') {
						timeoutId = setTimeout(poll, 2000);

						return;
					}

					setStatus(json);
				})
				.catch(() => {
					if (!unmounted) {
						setStatus({
							errorMessage: Liferay.Language.get(
								'an-unexpected-error-occurred'
							),
							status: 'failed',
						});
					}
				});
		};

		poll();

		return () => {
			unmounted = true;

			clearTimeout(timeoutId);
		};
	}, [getStatusURL]);

	return (
		<div className="sheet">
			<h2 className="sheet-title">
				{sub(Liferay.Language.get('split-x'), ctCollectionName)}
			</h2>

			{status.status === 'in-progress' && (
				<>
					<ClayLoadingIndicator />

					<p className="sheet-text text-center">
						{Liferay.Language.get(
							'the-new-publications-are-being-created'
						)}
					</p>
				</>
			)}

			{status.status === 'failed' && (
				<ClayAlert displayType="danger">
					{status.errorMessage ||
						Liferay.Language.get('the-changes-could-not-be-moved')}
				</ClayAlert>
			)}

			{status.status === 'successful' && (
				<ul className="list-unstyled">
					{status.results.map((result, index) => (
						<li className="border-bottom mb-3 pb-3" key={index}>
							<strong>{result.name}</strong>

							<span className="ml-2 text-secondary">
								{sub(
									Liferay.Language.get('x-changes'),
									result.ctEntriesCount
								)}
							</span>

							{result.error ? (
								<div>
									<ClayLabel displayType="danger">
										{Liferay.Language.get('failed')}
									</ClayLabel>

									<span className="ml-2">
										{result.errorMessage}
									</span>
								</div>
							) : (
								<div>
									<ClayLabel displayType="success">
										{Liferay.Language.get('created')}
									</ClayLabel>

									<ClayLink
										className="ml-2"
										href={result.reviewURL}
									>
										{Liferay.Language.get('review-changes')}
									</ClayLink>

									<ClayLink
										className="ml-2"
										href={result.publishURL}
									>
										{Liferay.Language.get('publish')}
									</ClayLink>
								</div>
							)}
						</li>
					))}
				</ul>
			)}

			{status.status !== 'in-progress' && (
				<ClayLink href={reviewURL}>
					{sub(
						Liferay.Language.get(
							'review-the-remaining-changes-in-x'
						),
						ctCollectionName
					)}
				</ClayLink>
			)}
		</div>
	);
}
