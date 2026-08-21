import { LockOutlined, SecurityOutlined } from '@mui/icons-material';
import { Box, Tooltip } from '@mui/material';
import { type FC, useEffect, useMemo, useState } from 'react';

import { fetchPlatformGroupRoleIds } from '../../../../../actions/platform/platform-group/platform-group-action';
import {
  fetchPlatformRoleCapabilities,
  findPlatformRoles,
  searchPlatformRoles,
} from '../../../../../actions/platform/platform-role/platform-role-action';
import PaginationComponentV2 from '../../../../../components/common/queryable/pagination/PaginationComponentV2';
import { buildSearchPagination } from '../../../../../components/common/queryable/QueryableUtils';
import { useQueryable } from '../../../../../components/common/queryable/useQueryableWithLocalStorage';
import SelectListPicker, { type SelectListPickerElements } from '../../../../../components/common/SelectListPicker';
import { useFormatter } from '../../../../../components/i18n';
import { type PlatformRoleOutput } from '../../../../../utils/api-types';
import useAuth from '../../../../../utils/hooks/useAuth';
import { ENTITY_PLATFORM_ROLE_PREFIX, PLATFORM_ROLE_FILTERS } from '../../roles/platform_roles/platformRoles.queryable';

interface Props {
  platformGroupId: string;
  open: boolean;
  onClose: () => void;
  onSubmit: (roleIds: string[]) => void;
}

const PlatformGroupManageRoles: FC<Props> = ({
  platformGroupId,
  open,
  onClose,
  onSubmit,
}) => {
  const { t } = useFormatter();
  const { me } = useAuth();

  const [roleValues, setRoleValues] = useState<PlatformRoleOutput[]>([]);
  const [selectedRoleValues, setSelectedRoleValues] = useState<PlatformRoleOutput[]>([]);
  const [isLoading, setIsLoading] = useState(false);
  const [missingByRoleId, setMissingByRoleId] = useState<Record<string, string[]>>({});

  const userCapabilities = useMemo(
    () => new Set<string>((me.user_capabilities ?? []) as string[]),
    [me.user_capabilities],
  );

  useEffect(() => {
    if (open) {
      fetchPlatformGroupRoleIds(platformGroupId).then(
        (result: { data: string[] }) => {
          const ids = result.data ?? [];
          if (ids.length > 0) {
            findPlatformRoles(ids).then(
              (rolesResult: { data: PlatformRoleOutput[] }) => {
                setSelectedRoleValues(rolesResult.data ?? []);
              },
            );
          }
        },
      );
    }
  }, [open, platformGroupId]);

  const selectedIds = useMemo(() => selectedRoleValues.map(r => r.platform_role_id), [selectedRoleValues]);

  useEffect(() => {
    if (!open || roleValues.length === 0) {
      setMissingByRoleId({});
      return;
    }

    Promise.all(
      roleValues.map(role => fetchPlatformRoleCapabilities(role.platform_role_id).then(
        (result: { data: string[] }) => ({
          roleId: role.platform_role_id,
          capabilities: result.data ?? [],
        }),
      )),
    ).then((capabilitiesByRole) => {
      const nextMissingByRoleId: Record<string, string[]> = {};
      capabilitiesByRole.forEach(({ roleId, capabilities }) => {
        const missing = capabilities.filter(capability => !userCapabilities.has(capability));
        nextMissingByRoleId[roleId] = missing;
      });
      setMissingByRoleId(nextMissingByRoleId);
    });
  }, [open, roleValues, userCapabilities]);

  const isRoleLocked = (roleId: string): boolean => (missingByRoleId[roleId]?.length ?? 0) > 0;

  const toggleRole = (roleId: string, role: PlatformRoleOutput) => {
    if (isRoleLocked(roleId)) {
      return;
    }

    if (selectedIds.includes(roleId)) {
      setSelectedRoleValues(prev => prev.filter(r => r.platform_role_id !== roleId));
    } else {
      setSelectedRoleValues(prev => [...prev, role]);
    }
  };

  const lockTooltip = t(
    'The current user cannot add or remove this role because they do not have the required capabilities',
  );

  // Headers
  const elements: SelectListPickerElements<PlatformRoleOutput> = useMemo(() => ({
    icon: { value: () => <SecurityOutlined /> },
    headers: [
      {
        // Backend Queryable sort field (the output DTO exposes it as
        // platform_role_name, see platformRoles.queryable.ts).
        field: 'role_name',
        label: 'Name',
        isSortable: true,
        value: (role: PlatformRoleOutput) => (
          <Box
            sx={{
              display: 'flex',
              alignItems: 'center',
              gap: 0.5,
            }}
          >
            <span>{role.platform_role_name}</span>
            {isRoleLocked(role.platform_role_id) && (
              <Tooltip title={lockTooltip}>
                <span>
                  <LockOutlined
                    sx={{
                      color: 'text.disabled',
                      fontSize: 16,
                    }}
                  />
                </span>
              </Tooltip>
            )}
          </Box>
        ),
        width: 100,
      },
    ],
  }), [lockTooltip, missingByRoleId]);

  // Pagination
  const { queryableHelpers, searchPaginationInput } = useQueryable(buildSearchPagination({}));
  const paginationComponent = (
    <PaginationComponentV2
      fetch={input => searchPlatformRoles(input)}
      searchPaginationInput={searchPaginationInput}
      setContent={setRoleValues}
      setLoading={setIsLoading}
      entityPrefix={ENTITY_PLATFORM_ROLE_PREFIX}
      availableFilterNames={PLATFORM_ROLE_FILTERS}
      queryableHelpers={queryableHelpers}
    />
  );

  const handleClose = () => {
    setRoleValues([]);
    setSelectedRoleValues([]);
    setMissingByRoleId({});
    onClose();
  };

  const handleSubmit = () => {
    onSubmit(selectedRoleValues.map(r => r.platform_role_id));
    handleClose();
  };

  return (
    <SelectListPicker<PlatformRoleOutput>
      open={open}
      onClose={handleClose}
      onSubmit={handleSubmit}
      title={t('Manage the platform roles of this group')}
      headerComponent={paginationComponent}
      values={roleValues}
      elements={elements}
      selectedIds={selectedIds}
      disabledIds={roleValues.filter(role => isRoleLocked(role.platform_role_id)).map(role => role.platform_role_id)}
      onToggle={toggleRole}
      getId={element => element.platform_role_id}
      isLoading={isLoading}
    />
  );
};

export default PlatformGroupManageRoles;
