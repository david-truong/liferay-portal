/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import ClayAlert from '@clayui/alert';
import ClayButton from '@clayui/button';
import ClayForm, {ClayInput} from '@clayui/form';
import ClayLabel from '@clayui/label';
import {fetch, objectToFormData, sub} from 'frontend-js-web';
import React, {useState} from 'react';

const TYPE_APPROVED = 1;

const TYPE_CHANGES_REQUESTED = 2;

export default function PublicationReview({
	author,
	authorApprovalAllowed,
	canReview,
	namespace,
	requiredApprovalsCount,
	reviewState: initialReviewState,
	reviewURL,
}) {
	const [comment, setComment] = useState('');
	const [errorMessage, setErrorMessage] = useState(null);
	const [reviewState, setReviewState] = useState(initialReviewState);
	const [submitting, setSubmitting] = useState(false);

	const approveDisabled = author && !authorApprovalAllowed;

	const handleReview = (type) => {
		setErrorMessage(null);
		setSubmitting(true);

		fetch(reviewURL, {
			body: objectToFormData({
				[`${namespace}comment`]: comment,
				[`${namespace}type`]: type,
			}),
			method: 'POST',
		})
			.then((response) => response.json())
			.then((json) => {
				if (json.errorMessage) {
					setErrorMessage(json.errorMessage);

					return;
				}

				setComment('');
				setReviewState(json);
			})
			.catch(() => {
				setErrorMessage(
					Liferay.Language.get('an-unexpected-error-occurred')
				);
			})
			.finally(() => setSubmitting(false));
	};

	const commentId = `${namespace}reviewComment`;

	return (
		<div className="container-fluid publication-review py-3">
			<div className="align-items-center d-flex">
				<h2 className="h4 mb-0 mr-3">
					{Liferay.Language.get('review')}
				</h2>

				{requiredApprovalsCount > 0 && (
					<ClayLabel
						displayType={
							reviewState.approvalsCount >= requiredApprovalsCount
								? 'success'
								: 'warning'
						}
					>
						{sub(
							Liferay.Language.get('x-of-x-approvals'),
							reviewState.approvalsCount,
							requiredApprovalsCount
						)}
					</ClayLabel>
				)}

				{reviewState.changesRequested && (
					<ClayLabel displayType="danger">
						{Liferay.Language.get('changes-requested')}
					</ClayLabel>
				)}
			</div>

			{errorMessage && (
				<ClayAlert
					displayType="danger"
					onClose={() => setErrorMessage(null)}
					title={`${Liferay.Language.get('error')}:`}
				>
					{errorMessage}
				</ClayAlert>
			)}

			{canReview && (
				<ClayForm
					className="mt-3"
					onSubmit={(event) => event.preventDefault()}
				>
					<ClayForm.Group>
						<label htmlFor={commentId}>
							{Liferay.Language.get('comment')}
						</label>

						<ClayInput
							component="textarea"
							id={commentId}
							onChange={(event) => setComment(event.target.value)}
							value={comment}
						/>
					</ClayForm.Group>

					<ClayButton.Group spaced>
						<ClayButton
							disabled={submitting || approveDisabled}
							displayType="primary"
							onClick={() => handleReview(TYPE_APPROVED)}
						>
							{Liferay.Language.get('approve')}
						</ClayButton>

						<ClayButton
							disabled={submitting}
							displayType="secondary"
							onClick={() => handleReview(TYPE_CHANGES_REQUESTED)}
						>
							{Liferay.Language.get('request-changes')}
						</ClayButton>
					</ClayButton.Group>

					{approveDisabled && (
						<ClayForm.FeedbackGroup>
							<ClayForm.Text>
								{Liferay.Language.get(
									'you-cannot-approve-a-publication-that-contains-your-own-changes'
								)}
							</ClayForm.Text>
						</ClayForm.FeedbackGroup>
					)}
				</ClayForm>
			)}

			{reviewState.reviews.length ? (
				<ul
					aria-label={Liferay.Language.get('review-history')}
					className="list-unstyled mb-0 mt-3"
				>
					{reviewState.reviews.map((review, index) => (
						<li className="mb-2" key={index}>
							<strong className="mr-2">{review.userName}</strong>

							{review.type === 'approved' ? (
								<ClayLabel displayType="success">
									{Liferay.Language.get('approved')}
								</ClayLabel>
							) : (
								<ClayLabel displayType="danger">
									{Liferay.Language.get('changes-requested')}
								</ClayLabel>
							)}

							{review.outdated && (
								<ClayLabel displayType="secondary">
									{Liferay.Language.get('outdated')}
								</ClayLabel>
							)}

							<span
								className="text-secondary"
								title={review.createDate}
							>
								{review.timeDescription}
							</span>

							{review.comment && (
								<div className="text-break">
									{review.comment}
								</div>
							)}
						</li>
					))}
				</ul>
			) : (
				<p className="mb-0 mt-3 text-secondary">
					{Liferay.Language.get('this-publication-has-no-reviews-yet')}
				</p>
			)}
		</div>
	);
}
