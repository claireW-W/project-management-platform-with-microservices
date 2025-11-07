import type { IResourceItem } from "@refinedev/core";

import {
  DashboardOutlined,
  ProjectOutlined,
  AppstoreOutlined,
  ClockCircleOutlined
} from "@ant-design/icons";

export const resources: IResourceItem[] = [
  {
    name: "projects",
    list: "/projects",
    show: "/projects/:id",
    meta: {
      icon: <ProjectOutlined />
    }
  },
  {
    name: "board",
    list: "/projects/:id/board",
    meta: {
      parent: "projects",
      icon: <DashboardOutlined />
    }
  },
  {
    name: "timeline",
    list: "/projects/:id/timeline", // Define timeline route
    meta: {
      parent: "projects", // Specify as child module of projects
      icon: <ClockCircleOutlined /> // Use a time-related icon
    }
  },
  {
    name: "backlog",
    list: "/projects/:id/backlog",
    meta: {
      parent: "projects",
      icon: <AppstoreOutlined />
    }
  }
];
