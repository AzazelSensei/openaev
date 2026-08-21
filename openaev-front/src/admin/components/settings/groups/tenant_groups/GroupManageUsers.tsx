import { LockOutlined, PersonOutlined } from '@mui/icons-material';
import { Box, Tooltip } from '@mui/material';
import { type FunctionComponent, useEffect, useMemo, useState } from 'react';

import { fetchRoles } from '../../../../../actions/roles/roles-actions';
import { findUsers, searchUsers } from '../../../../../actions/users/User';
import { type Page } from '../../../../../components/common/queryable/Page';
import PaginationComponentV2 from '../../../../../components/common/queryable/pagination/PaginationComponentV2';
import { buildSearchPagination } from '../../../../../components/common/queryable/QueryableUtils';
import { useQueryable } from '../../../../../components/common/queryable/useQueryableWithLocalStorage';
import SelectListPicker, { type SelectListPickerElements } from '../../../../../components/common/SelectListPicker';
import { useFormatter } from '../../../../../components/i18n';
import ItemTags from '../../../../../components/ItemTags';
import { type RoleOutput, type SearchPaginationInput, type UserOutput } from '../../../../../utils/api-types';
import { useAppDispatch } from '../../../../../utils/hooks';
import useAuth from '../../../../../utils/hooks/useAuth';
import { resolveUserName } from '../../../../../utils/String';

interface Props {
  initialState: string[];
  groupName: string;
  open: boolean;
  onClose: () => void;
  onSubmit: (userIds: string[]) => void;
  groupRoleIds?: string[];
  searchUsersFn?: (input: SearchPaginationInput) => Promise<{ data: Page<UserOutput> }>;
  findUsersFn?: (userIds: string[]) => Promise<{ data: UserOutput[] }>;
  fetchRoleCapabilitiesFn?: (roleIds: string[]) => Promise<string[][]>;
}

const GroupManageUsers: FunctionComponent<Props> = ({
  initialState = [],
  groupName,
  open,
  onClose,
  onSubmit,
  groupRoleIds = [],
  searchUsersFn = searchUsers,
  findUsersFn = findUsers,
  fetchRoleCapabilitiesFn,
}) => {
  // Standard hooks
  const { t } = useFormatter();
  const { me } = useAuth();
  const dispatch = useAppDispatch();

  const [userValues, setUserValues] = useState<UserOutput[]>([]);
  const [selectedUserValues, setSelectedUserValues] = useState<UserOutput[]>([]);
  const [isLoading, setIsLoading] = useState<boolean>(false);
  const [missingRoleCapabilities, setMissingRoleCapabilities] = useState<string[]>([]);

  const userCapabilities = useMemo(
    () => new Set<string>((me.user_capabilities ?? []) as string[]),
    [me.user_capabilities],
  );

  const resolveTenantRoleCapabilities = (roleIds: string[]) => {
    return dispatch(fetchRoles())
      .then((result: { entities: { roles: Record<string, RoleOutput> } }) => {
        const rolesById = result.entities.roles;
        return roleIds.map(roleId => rolesById[roleId]?.role_capabilities ?? []);
      });
  };

  const resolveRoleCapabilities = (roleIds: string[]) => {
    if (fetchRoleCapabilitiesFn) {
      return fetchRoleCapabilitiesFn(roleIds);
    }
    return resolveTenantRoleCapabilities(roleIds);
  };

  useEffect(() => {
    if (open) {
      findUsersFn(initialState).then(result => setSelectedUserValues(result.data));

      if (groupRoleIds.length === 0) {
        setMissingRoleCapabilities([]);
        return;
      }

      resolveRoleCapabilities(groupRoleIds).then((roleCapabilities: string[][]) => {
        const missing = new Set<string>();
        roleCapabilities.forEach((capabilities: string[]) => {
          capabilities.forEach((capability: string) => {
            if (!userCapabilities.has(capability)) {
              missing.add(capability);
            }
          });
        });
        setMissingRoleCapabilities(Array.from(missing).sort((a, b) => a.localeCompare(b)));
      });
    }
  }, [open, initialState, groupRoleIds, userCapabilities]);

  const isMembershipLocked = missingRoleCapabilities.length > 0;

  const selectedIds = useMemo(() => selectedUserValues.map(v => v.user_id), [selectedUserValues]);

  const toggleUser = (userId: string, user: UserOutput) => {
    if (isMembershipLocked) {
      return;
    }

    if (selectedIds.includes(userId)) {
      setSelectedUserValues(selectedUserValues.filter(v => v.user_id !== userId));
    } else {
      setSelectedUserValues([...selectedUserValues, user]);
    }
  };

  // Headers
  const elements: SelectListPickerElements<UserOutput> = useMemo(() => ({
    icon: { value: () => <PersonOutlined /> },
    headers: [
      {
        field: 'user_email',
        label: 'Name',
        isSortable: true,
        value: (user: UserOutput) => resolveUserName(user),
        width: 50,
      },
      {
        field: 'user_organization_name',
        label: 'Organization',
        value: (user: UserOutput) => user.user_organization_name ?? '',
        width: 20,
      },
      {
        field: 'user_tags',
        label: 'Tags',
        value: (user: UserOutput) => <ItemTags variant="list" limit={1} tags={user.user_tags} />,
        width: 30,
      },
    ],
  }), []);

  // Pagination
  const { queryableHelpers, searchPaginationInput } = useQueryable(buildSearchPagination({}));
  const paginationComponent = (
    <PaginationComponentV2
      fetch={input => searchUsersFn(input)}
      searchPaginationInput={searchPaginationInput}
      setContent={setUserValues}
      setLoading={setIsLoading}
      entityPrefix="user"
      availableFilterNames={['user_tags']}
      queryableHelpers={queryableHelpers}
    />
  );

  const handleClose = () => {
    setUserValues([]);
    setMissingRoleCapabilities([]);
    onClose();
  };
  const handleSubmit = () => {
    if (isMembershipLocked) {
      return;
    }
    onSubmit(selectedUserValues.map(u => u.user_id));
    handleClose();
  };

  const title = t('Manage users for group: {groupName}', { groupName });
  const lockTooltip = t(
    'The current user cannot add or remove users from this group because required role capabilities are missing: {capabilities}',
    { capabilities: missingRoleCapabilities.join(', ') },
  );

  let headerActions;
  if (isMembershipLocked) {
    headerActions = (
      <Tooltip title={lockTooltip}>
        <Box
          sx={{
            display: 'flex',
            alignItems: 'center',
          }}
        >
          <LockOutlined sx={{ color: 'text.disabled' }} />
        </Box>
      </Tooltip>
    );
  }

  return (
    <SelectListPicker<UserOutput>
      open={open}
      onClose={handleClose}
      onSubmit={handleSubmit}
      title={title}
      headerActions={headerActions}
      headerComponent={paginationComponent}
      values={userValues}
      elements={elements}
      sortHelpers={queryableHelpers.sortHelpers}
      selectedIds={selectedIds}
      disableToggle={isMembershipLocked}
      onToggle={toggleUser}
      getId={element => element.user_id}
      isLoading={isLoading}
      submitDisabled={isMembershipLocked}
    />
  );
};

export default GroupManageUsers;
