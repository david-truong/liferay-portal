/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.change.tracking.spi.listener;

import com.liferay.change.tracking.spi.exception.CTEventException;

/**
 * CT event listeners are used for extending change tracking behavior into
 * additional types of storage. Examples include: file system, message bus, and
 * search index.
 *
 * <p>
 * Listeners are registered as OSGi services. For each event, every listener is
 * called on the thread that performs the operation, one at a time, in
 * descending order of its <code>service.ranking</code> property. Listeners with
 * the same ranking are called in the order they were registered.
 * </p>
 *
 * <p>
 * A {@link CTEventException} thrown by a listener is logged, and the operation
 * and the remaining listeners continue. Any other exception thrown by a
 * listener that runs inside a transaction skips the remaining listeners and
 * rolls back the whole operation.
 * </p>
 *
 * <p>
 * Publishing a {@link com.liferay.change.tracking.model.CTCollection} runs in
 * its own transaction and calls the publish events in this order:
 * </p>
 *
 * <ol>
 * <li>
 * {@link #onBeforePublish(long)}, inside the publish transaction
 * </li>
 * <li>
 * {@link #onAfterPublish(long)}, inside the publish transaction
 * </li>
 * <li>
 * {@link #onAfterPublishCommit(long)}, after the publish transaction commits
 * </li>
 * </ol>
 *
 * <p>
 * When the publish fails at any point, including when a listener throws an
 * exception other than {@link CTEventException}, the publish transaction rolls
 * back, {@link #onAfterPublishCommit(long)} is not called, and {@link
 * #onPublishFailure(long, Throwable)} is called instead. Work that must not
 * roll back the publish, or that must not happen unless the publish is
 * durable, such as sending messages, reindexing, or notifying users, belongs
 * in {@link #onAfterPublishCommit(long)}.
 * </p>
 *
 * @author Preston Crary
 */
public interface CTEventListener {

	/**
	 * Called after copying the source CTCollection into the target
	 * CTCollection, when reverting a published {@link
	 * com.liferay.change.tracking.model.CTCollection}.
	 *
	 * <p>
	 * This runs inside the transaction of the revert, with the {@link
	 * com.liferay.portal.kernel.change.tracking.CTCollectionThreadLocal} value
	 * of the caller. An exception other than {@link CTEventException} rolls
	 * back the revert.
	 * </p>
	 *
	 * @param  sourceCTCollectionId the change tracking collection ID of the
	 *         source {@link com.liferay.change.tracking.model.CTCollection}
	 * @param  targetCTCollectionId the change tracking collection ID of the
	 *         target {@link com.liferay.change.tracking.model.CTCollection}
	 * @throws CTEventException if a exception occurred
	 */
	public default void onAfterCopy(
			long sourceCTCollectionId, long targetCTCollectionId)
		throws CTEventException {
	}

	/**
	 * Called after checking conflicts and publishing the {@link
	 * com.liferay.change.tracking.model.CTCollection}.
	 *
	 * <p>
	 * This runs inside the publish transaction, after every change is moved to
	 * production and the publication is marked as approved, with the {@link
	 * com.liferay.portal.kernel.change.tracking.CTCollectionThreadLocal} set to
	 * production. Changes made here are published atomically with the
	 * publication. An exception other than {@link CTEventException} rolls back
	 * the publish.
	 * </p>
	 *
	 * @param  ctCollectionId the collection ID of the {@link
	 *         com.liferay.change.tracking.model.CTCollection} being published
	 * @throws CTEventException if an exception occurred
	 */
	public default void onAfterPublish(long ctCollectionId)
		throws CTEventException {
	}

	/**
	 * Called after the transaction that published the {@link
	 * com.liferay.change.tracking.model.CTCollection} commits.
	 *
	 * <p>
	 * This runs outside the publish transaction, with the {@link
	 * com.liferay.portal.kernel.change.tracking.CTCollectionThreadLocal} set to
	 * production, and is not called when the publish rolls back. Every
	 * exception thrown here is logged and cannot undo the publish.
	 * </p>
	 *
	 * @param  ctCollectionId the collection ID of the {@link
	 *         com.liferay.change.tracking.model.CTCollection} that was
	 *         published
	 * @throws CTEventException if an exception occurred
	 */
	public default void onAfterPublishCommit(long ctCollectionId)
		throws CTEventException {
	}

	/**
	 * Called before checking conflicts and publishing the {@link
	 * com.liferay.change.tracking.model.CTCollection}.
	 *
	 * <p>
	 * This runs inside the publish transaction, with the {@link
	 * com.liferay.portal.kernel.change.tracking.CTCollectionThreadLocal} set to
	 * the collection ID being published, so changes made here are part of the
	 * publication. An exception other than {@link CTEventException} rolls back
	 * the publish.
	 * </p>
	 *
	 * @param  ctCollectionId the collection ID of the {@link
	 *         com.liferay.change.tracking.model.CTCollection} being published
	 * @throws CTEventException if an exception occurred
	 */
	public default void onBeforePublish(long ctCollectionId)
		throws CTEventException {
	}

	/**
	 * Called before deleting a {@link
	 * com.liferay.change.tracking.model.CTCollection}.
	 *
	 * <p>
	 * This runs inside the transaction of the deletion, with the {@link
	 * com.liferay.portal.kernel.change.tracking.CTCollectionThreadLocal} value
	 * of the caller. An exception other than {@link CTEventException} rolls
	 * back the deletion.
	 * </p>
	 *
	 * @param  ctCollectionId the collection ID of the {@link
	 *         com.liferay.change.tracking.model.CTCollection} being deleted
	 * @throws CTEventException if an exception occurred
	 */
	public default void onBeforeRemove(long ctCollectionId)
		throws CTEventException {
	}

	/**
	 * Called after publishing the {@link
	 * com.liferay.change.tracking.model.CTCollection} fails and the publish
	 * transaction rolls back.
	 *
	 * <p>
	 * This runs outside the publish transaction, with the {@link
	 * com.liferay.portal.kernel.change.tracking.CTCollectionThreadLocal} set to
	 * production. Every exception thrown here is logged and does not replace
	 * the failure of the publish.
	 * </p>
	 *
	 * @param  ctCollectionId the collection ID of the {@link
	 *         com.liferay.change.tracking.model.CTCollection} that failed to
	 *         publish
	 * @param  throwable the cause of the failure
	 * @throws CTEventException if an exception occurred
	 */
	public default void onPublishFailure(
			long ctCollectionId, Throwable throwable)
		throws CTEventException {
	}

}
