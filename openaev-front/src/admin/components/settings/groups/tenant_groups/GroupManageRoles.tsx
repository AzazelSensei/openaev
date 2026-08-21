import { LockOutlined, SecurityOutlined } from '@mui/icons-material';
import { Box, Button, Checkbox, Divider, Tooltip } from '@mui/material';
import { useTheme } from '@mui/material/styles';
import { type FC, useEffect, useMemo, useState } from 'react';

import { fetchRoles } from '../../../../../actions/roles/roles-actions';
import Drawer from '../../../../../components/common/Drawer';
import { useFormatter } from '../../../../../components/i18n';
import { type RoleOutput } from '../../../../../utils/api-types';
import { useAppDispatch } from '../../../../../utils/hooks';
import useAuth from '../../../../../utils/hooks/useAuth';

interface GroupManageRolesProps {
  initialState: string[];
  groupName: string;
  open: boolean;
  onClose: () => void;
  onSubmit: (roleIds: string[]) => void;
}

const GroupManageRoles: FC<GroupManageRolesProps> = (
  {
    initialState,
    groupName,
    open,
    onClose,
    onSubmit,
  },
) => {
  const { t } = useFormatter();
  const theme = useTheme();
  const dispatch = useAppDispatch();
  const { me } = useAuth();

  const [roles, setRoles] = useState<RoleOutput[]>([]);
  const [selectedRoleIds, setSelectedRoleIds] = useState<string[]>(initialState);

  const userCapabilities = useMemo(() => new Set<string>((me.user_capabilities ?? []) as string[]), [me.user_capabilities]);

  const getMissingCapabilities = (role: RoleOutput): string[] => {
    const roleCapabilities = role.role_capabilities ?? [];
    return roleCapabilities.filter(capability => !userCapabilities.has(capability));
  };

  const isRoleLocked = (role: RoleOutput): boolean => getMissingCapabilities(role).length > 0;

  const handleToggleRole = (role: RoleOutput) => {
    if (isRoleLocked(role)) {
      return;
    }

    const roleId = role.role_id;
    setSelectedRoleIds(prev =>
      prev.includes(roleId)
        ? prev.filter(id => id !== roleId)
        : [...prev, roleId],
    );
  };

  const fetchRolesToLoad = () => {
    return dispatch(fetchRoles())
      .then((result: { entities: { roles: Record<string, RoleOutput> } }) => {
        const rolesArray = Object.values(result.entities.roles);
        setRoles(rolesArray);
      });
  };

  useEffect(() => {
    if (open) {
      fetchRolesToLoad();
    }
  }, [open]);

  const handleClose = () => {
    setRoles([]);
    onClose();
  };

  const handleSubmit = () => {
    onSubmit(selectedRoleIds);
    handleClose();
  };

  const title = t('Manage roles for group: {groupName}', { groupName });

  return (
    <Drawer
      open={open}
      handleClose={onClose}
      title={title}
    >
      <Box>
        {roles.map(role => (
          <div key={role.role_id}>
            <Box display="flex" alignItems="center" gap={theme.spacing(2)} justifyContent="space-between">
              <div style={{
                display: 'flex',
                alignItems: 'center',
                gap: theme.spacing(1),
              }}
              >
                <SecurityOutlined />
                <p>{role.role_name}</p>
                {isRoleLocked(role) && (
                  <Tooltip
                    title={t(
                      'The current user cannot add or remove this role because they do not have the required capabilities',
                    )}
                  >
                    <LockOutlined
                      sx={{
                        color: 'text.disabled',
                        fontSize: 16,
                      }}
                    />
                  </Tooltip>
                )}
              </div>
              <Checkbox
                disabled={isRoleLocked(role)}
                checked={selectedRoleIds.includes(role.role_id)}
                onChange={() => handleToggleRole(role)}
              />
            </Box>
            <Divider />
          </div>
        ))}

        <div style={{
          float: 'right',
          marginTop: theme.spacing(2),
        }}
        >
          <Button variant="outlined" color="primary" style={{ marginRight: theme.spacing(1) }} onClick={onClose}>
            {t('Cancel')}
          </Button>
          <Button variant="contained" color="primary" onClick={handleSubmit}>
            {t('Update')}
          </Button>
        </div>
      </Box>
    </Drawer>
  );
};

export default GroupManageRoles;
